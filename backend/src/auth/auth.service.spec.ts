import type { JwtService } from '@nestjs/jwt';
import type Redis from 'ioredis';
import type { Repository } from 'typeorm';
import type { EventsGateway } from '../events/events.gateway';
import type { Block } from '../users/block.entity';
import { Device } from './device.entity';
import { AuthService } from './auth.service';
import type { TermiiService } from './termii.service';
import { User } from './user.entity';
import { BadRequestException } from '@nestjs/common';

describe('AuthService.verifyOtp', () => {
  it('issues a full session token after OTP verification for an existing account', async () => {
    const user = Object.assign(new User(), {
      id: 'user-id',
      phone: '2348012345678',
      pinHash: 'legacy-hash',
    });
    const users = {
      findOne: jest.fn().mockResolvedValue(user),
      save: jest.fn().mockImplementation(async (savedUser) => savedUser),
    };
    const redis = {
      get: jest.fn().mockResolvedValue('otp-reference'),
      del: jest.fn().mockResolvedValue(1),
    };
    const termii = {
      verifyOtp: jest.fn().mockResolvedValue({ verified: 'True' }),
    };
    const jwt = {
      sign: jest.fn().mockReturnValue('session-token'),
    };
    const events = { disconnectUser: jest.fn() };
    const service = new AuthService(
      users as unknown as Repository<User>,
      {} as Repository<Device>,
      {} as Repository<Block>,
      termii as unknown as TermiiService,
      redis as unknown as Redis,
      jwt as unknown as JwtService,
      events as unknown as EventsGateway,
    );
    const previousBypass = process.env.DEV_OTP_BYPASS;
    process.env.DEV_OTP_BYPASS = 'false';

    try {
      await expect(service.verifyOtp('+2348012345678', '123456')).resolves.toEqual({
        token: 'session-token',
        userId: 'user-id',
      });
    } finally {
      if (previousBypass === undefined) {
        delete process.env.DEV_OTP_BYPASS;
      } else {
        process.env.DEV_OTP_BYPASS = previousBypass;
      }
    }

    expect(termii.verifyOtp).toHaveBeenCalledWith(
      'otp-reference',
      '123456',
    );
    expect(jwt.sign).toHaveBeenCalledWith({
      sub: 'user-id',
      sid: user.sessionId,
    });
    expect(events.disconnectUser).toHaveBeenCalledWith('user-id');
  });
});

describe('AuthService.matchContacts', () => {
  const createService = (
    users: { find: jest.Mock },
    blocks: { find: jest.Mock },
  ) =>
    new AuthService(
      users as unknown as Repository<User>,
      {} as Repository<Device>,
      blocks as unknown as Repository<Block>,
      {} as TermiiService,
      {} as Redis,
      {} as JwtService,
      {} as EventsGateway,
    );

  it('normalizes contacts and excludes the caller and blocked users', async () => {
    const users = { find: jest.fn().mockResolvedValue([]) };
    const blocks = {
      find: jest
        .fn()
        .mockResolvedValue([{ blockerId: 'caller', blockedId: 'blocked' }]),
    };
    const service = createService(users, blocks);

    await service.matchContacts('caller', [
      '08012345678',
      '+234 801 234 5678',
    ]);

    const where = users.find.mock.calls[0][0].where;
    expect(where.phone.value).toEqual(['2348012345678']);
    expect(where.id.value).toEqual(['caller', 'blocked']);
  });

  it('rejects contact lists larger than 500 instead of truncating them', async () => {
    const users = { find: jest.fn() };
    const blocks = { find: jest.fn() };
    const service = createService(users, blocks);

    await expect(
      service.matchContacts('caller', Array(501).fill('08012345678')),
    ).rejects.toThrow(BadRequestException);
    expect(blocks.find).not.toHaveBeenCalled();
    expect(users.find).not.toHaveBeenCalled();
  });

  it('rejects malformed contact phone values', async () => {
    const users = { find: jest.fn() };
    const blocks = { find: jest.fn() };
    const service = createService(users, blocks);

    await expect(
      service.matchContacts('caller', ['not-a-phone']),
    ).rejects.toThrow(BadRequestException);
    expect(blocks.find).not.toHaveBeenCalled();
  });
});

describe('AuthService.deleteDevice', () => {
  it('removes the device and disconnects the user socket', async () => {
    const manager = {
      update: jest.fn().mockResolvedValue({ affected: 1 }),
      delete: jest.fn().mockResolvedValue({ affected: 1 }),
    };
    const users = {
      manager: {
        transaction: jest.fn(
          async (work: (transactionManager: typeof manager) => Promise<unknown>) =>
            work(manager),
        ),
      },
    };
    const events = { disconnectUser: jest.fn() };
    const service = new AuthService(
      users as unknown as Repository<User>,
      {} as Repository<Device>,
      {} as Repository<Block>,
      {} as TermiiService,
      {} as Redis,
      {} as JwtService,
      events as unknown as EventsGateway,
    );

    await expect(
      service.deleteDevice('user-id', 'device-token'),
    ).resolves.toEqual({ ok: true });

    expect(manager.update).toHaveBeenCalledWith(
      User,
      { id: 'user-id' },
      { sessionId: expect.any(String) },
    );
    expect(manager.delete).toHaveBeenCalledWith(Device, {
      userId: 'user-id',
      fcmToken: 'device-token',
    });
    expect(events.disconnectUser).toHaveBeenCalledWith('user-id');
  });
});

describe('AuthService.registerDevice token refresh', () => {
  it('replaces a prior FCM token for the authenticated device', async () => {
    const device = { userId: 'user-id', fcmToken: 'old-token' };
    const devices = {
      findOne: jest.fn(
        async (options: { where: { fcmToken: string } }) =>
          options.where.fcmToken === device.fcmToken ? device : null,
      ),
      find: jest.fn(),
      save: jest.fn(async (savedDevice) => savedDevice),
    };
    const service = new AuthService(
      {} as Repository<User>,
      devices as unknown as Repository<Device>,
      {} as Repository<Block>,
      {} as TermiiService,
      {} as Redis,
      {} as JwtService,
      {} as EventsGateway,
    );

    await expect(
      service.registerDevice('user-id', 'new-token', false, 'old-token'),
    ).resolves.toEqual({ ok: true, loggedOut: false });

    expect(device.fcmToken).toBe('new-token');
    expect(devices.save).toHaveBeenCalledWith(device);
  });
});
