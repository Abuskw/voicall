import {
  BadRequestException,
  HttpException,
  Inject,
  Injectable,
} from '@nestjs/common';
import { randomUUID } from 'node:crypto';
import { JwtService } from '@nestjs/jwt';
import { InjectRepository } from '@nestjs/typeorm';
import Redis from 'ioredis';
import { getMessaging } from 'firebase-admin/messaging';
import { REDIS } from '../redis.provider';
import { TermiiService } from './termii.service';
import { User } from './user.entity';
import { Device } from './device.entity';
import { In, Not, Repository } from 'typeorm';
import { Block } from '../users/block.entity';
import { v2 as cloudinary } from 'cloudinary';
import { EventsGateway } from '../events/events.gateway';
@Injectable()
export class AuthService {
  constructor(
  @InjectRepository(User) private users: Repository<User>,
  @InjectRepository(Device) private devices: Repository<Device>,
  @InjectRepository(Block) private blocks: Repository<Block>,
  private termii: TermiiService,
  @Inject(REDIS) private redis: Redis,
  private jwt: JwtService,
  private events: EventsGateway,

) {}
        // Test account — the ONLY phone that bypasses Termii OTP
  private static readonly BYPASS_PHONE = '2348112345678'; // 08112345678, normalized
  private static readonly BYPASS_CODE = '123456';
async uploadAvatar(
  userId: string,
  file: { buffer: Buffer; mimetype: string },
) {
  if (!file) throw new HttpException('No file', 400);
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.mimetype)) {
    throw new HttpException('Only JPEG, PNG, or WebP images are allowed', 400);
  }
  if (file.buffer.length === 0) {
    throw new HttpException('Empty file', 400);
  }
  if (file.buffer.length > 2 * 1024 * 1024) {
    throw new HttpException('Avatar must be 2 MB or smaller', 413);
  }
  const jpeg = file.buffer.length >= 3 &&
    file.buffer[0] === 0xff &&
    file.buffer[1] === 0xd8 &&
    file.buffer[2] === 0xff;
  const png = file.buffer.length >= 8 &&
    file.buffer.subarray(0, 8).equals(Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]));
  const webp = file.buffer.length >= 12 &&
    file.buffer.subarray(0, 4).toString('ascii') === 'RIFF' &&
    file.buffer.subarray(8, 12).toString('ascii') === 'WEBP';
  if (!jpeg && !png && !webp) {
    throw new HttpException('Invalid or unsupported image data', 400);
  }

  const user = await this.users.findOne({ where: { id: userId } });
  if (!user) throw new HttpException('User not found', 404);

  cloudinary.config({
    cloud_name: process.env.CLOUDINARY_CLOUD_NAME,
    api_key: process.env.CLOUDINARY_API_KEY,
    api_secret: process.env.CLOUDINARY_API_SECRET,
  });

  const result: any = await new Promise((resolve, reject) => {
    cloudinary.uploader.upload_stream(
      {
        folder: 'voicall/avatars',
        public_id: `avatar_${userId}`,
        overwrite: true,
        invalidate: true,
        transformation: [
          { width: 256, height: 256, crop: 'fill', gravity: 'face' },
          { quality: 'auto', fetch_format: 'auto' },
        ],
      },
      (error, result) => (error ? reject(error) : resolve(result)),
    ).end(file.buffer);
  });

  user.photoUrl = result.secure_url;
  await this.users.save(user);

  return { ok: true, photoUrl: result.secure_url };
}
  async requestOtp(rawPhone: string) {
    if (!rawPhone) throw new HttpException('phone required', 400);
    const phone = this.normalize(rawPhone);

    // Test account — no SMS sent, bypass code works
    if (
      process.env.DEV_OTP_BYPASS === 'true' &&
      phone === AuthService.BYPASS_PHONE
    ) {
      return { ok: true };
    }

    // Rate limit — cooldown between requests
    if (await this.redis.get(`otp:cd:${phone}`)) {
      throw new HttpException('Wait before retrying', 429);
    }

    // Real Termii SMS for all other numbers
    const { pinId } = await this.termii.sendOtp(phone);

    await this.redis.set(`otp:${phone}`, pinId, 'EX', 600);
    await this.redis.set(`otp:cd:${phone}`, '1', 'EX', 60);
    return { ok: true };
  }

  async verifyOtp(rawPhone: string, pin: string) {
    if (!rawPhone || !pin) {
      throw new HttpException(
        'phone and verification code required',
        400,
      );
    }
    const phone = this.normalize(rawPhone);

    let user: User | null = null;

    // Test account — the ONLY number that bypasses Termii
    if (
      process.env.DEV_OTP_BYPASS === 'true' &&
      phone === AuthService.BYPASS_PHONE
    ) {
      if (pin !== AuthService.BYPASS_CODE) {
        throw new HttpException('Wrong code', 401);
      }
      user = await this.users.findOne({ where: { phone } });
      if (!user) {
        user = await this.users.save(
          this.users.create({ phone, phoneVerified: true }),
        );
      }
    } else {
      // Real Termii flow for all other numbers
      const pinId = await this.redis.get(`otp:${phone}`);
      if (!pinId) throw new HttpException('OTP expired', 400);
    const result = await this.termii.verifyOtp(pinId, pin);
const verifiedStr = String(result.verified).toLowerCase();
if (verifiedStr !== 'true') {
  throw new HttpException('Wrong code', 401);
}
      await this.redis.del(`otp:${phone}`);

      user = await this.users.findOne({ where: { phone } });
      if (!user) {
        user = await this.users.save(
          this.users.create({ phone, phoneVerified: true }),
        );
      }
    }

    // Session handling — unchanged
    const sessionId = randomUUID();
    user.sessionId = sessionId;
    await this.users.save(user);
    this.events.disconnectUser(user.id);

    return {
      token: this.jwt.sign({ sub: user.id, sid: sessionId }),
      userId: user.id,
    };
  }
async registerDevice(
  userId: string,
  fcmToken: string,
  isLogin = false,
  previousFcmToken?: string,
) {
  if (!fcmToken) throw new HttpException('token required', 400);

  if (isLogin) {
  const otherDevices = await this.devices.find({
    where: { userId, fcmToken: Not(fcmToken) },
  });
  for (const old of otherDevices) {
    await this.push(old.fcmToken, { type: 'session_replaced' });
  }
  this.events.disconnectUser(userId);   // ← NEW — disconnects any currently-connected socket
  await this.devices.delete({ userId, fcmToken: Not(fcmToken) });
} else {
    let thisDevice = await this.devices.findOne({
      where: { userId, fcmToken },
    });
    if (!thisDevice && previousFcmToken && previousFcmToken !== fcmToken) {
      thisDevice = await this.devices.findOne({
        where: { userId, fcmToken: previousFcmToken },
      });
      if (thisDevice) {
        const conflictingDevice = await this.devices.findOne({
          where: { fcmToken },
        });
        if (conflictingDevice && conflictingDevice.userId !== userId) {
          throw new HttpException('Device token is already registered', 409);
        }
        if (conflictingDevice) {
          await this.devices.delete({ userId, fcmToken: previousFcmToken });
        } else {
          thisDevice.fcmToken = fcmToken;
          await this.devices.save(thisDevice);
        }
      }
    }
    if (!thisDevice && !previousFcmToken) {
      const activeDevices = await this.devices.find({ where: { userId } });
      if (activeDevices.length === 1) {
        const conflictingDevice = await this.devices.findOne({
          where: { fcmToken },
        });
        if (conflictingDevice && conflictingDevice.userId !== userId) {
          throw new HttpException('Device token is already registered', 409);
        }
        activeDevices[0].fcmToken = fcmToken;
        await this.devices.save(activeDevices[0]);
        thisDevice = activeDevices[0];
      }
    }
    if (!thisDevice) {
      return { ok: false, loggedOut: true };
    }
  }

  // Upsert this device
  const existing = await this.devices.findOne({ where: { fcmToken } });
  if (existing) {
    existing.userId = userId;
    await this.devices.save(existing);
  } else {
    await this.devices.save(
      this.devices.create({ userId, fcmToken, platform: 'android' }),
    );
  }
  return { ok: true, loggedOut: false };
}
private async push(token: string, data: Record<string, string>) {
  try {
    await getMessaging().send({
      token,
      android: { priority: 'high' },
      data,
    });
  } catch (e: any) {
    console.warn(`FCM push failed: ${e.message}`);
  }
}
async deleteDevice(userId: string, fcmToken: string) {
  await this.users.manager.transaction(async (manager) => {
    const result = await manager.update(
      User,
      { id: userId },
      { sessionId: randomUUID() },
    );
    if (!result.affected) throw new HttpException('User not found', 404);
    await manager.delete(Device, { userId, fcmToken });
  });
  this.events.disconnectUser(userId);
  return { ok: true };
}
async listUsers(excludeUserId: string) {
  const users = await this.users.find({
    where: { id: Not(excludeUserId) },
    order: { createdAt: 'DESC' },
  });
 return users.map((u) => ({
  id: u.id,
  name: u.name ?? 'Unknown',
  phone: u.phone,
  photoUrl: u.photoUrl ?? null,   // ← add this line
}));
}
async matchContacts(userId: string, phones: unknown) {
  if (!Array.isArray(phones)) {
    throw new BadRequestException('phones must be an array');
  }
  if (phones.length > 500) {
    throw new BadRequestException('No more than 500 phone numbers are allowed');
  }
  if (phones.length === 0) return [];

  const inputPhones: unknown[] = phones;
  const unique = Array.from(
    new Set(
      inputPhones.map((phone) => {
        if (typeof phone !== 'string' || phone.length > 32) {
          throw new BadRequestException(
            'Each phone number must be a string of at most 32 characters',
          );
        }

        const normalized = this.normalize(phone);
        if (!/^[1-9]\d{7,14}$/.test(normalized)) {
          throw new BadRequestException('Each phone number must be valid');
        }

        return normalized;
      }),
    ),
  );

  const blocks = await this.blocks.find({
    where: [
      { blockerId: userId },
      { blockedId: userId },
    ],
  });
  const blockedIds = blocks.map((b) =>
    b.blockerId === userId ? b.blockedId : b.blockerId,
  );

  const excludedIds = Array.from(new Set([userId, ...blockedIds]));
  const users = await this.users.find({
    where: { phone: In(unique), id: Not(In(excludedIds)) },
  });
  return users.map((u) => ({
    id: u.id,
    name: u.name ?? 'Unknown',
    phone: u.phone,
    photoUrl: u.photoUrl ?? null,
  }));
}
async me(userId: string) {
  const user = await this.users.findOne({ where: { id: userId } });
  if (!user) throw new HttpException('User not found', 404);
  return {
    ok: true,
    user: {
      id: user.id,
      phone: user.phone,
      name: user.name ?? null,
      photoUrl: user.photoUrl ?? null,
    },
  };
}
async updateProfile(userId: string, name: string) {
  if (!name || name.trim().length < 2) {
    throw new HttpException('Name too short', 400);
  }
  const user = await this.users.findOne({ where: { id: userId } });
  if (!user) throw new HttpException('User not found', 404);
  user.name = name.trim();
  await this.users.save(user);
  return {
    ok: true,
    user: { id: user.id, phone: user.phone, name: user.name },
  };
}
  private normalize(p: string): string {
    let n = p.replace(/\D/g, '');
    if (n.startsWith('0')) n = '234' + n.slice(1);
    return n;
  }
}
