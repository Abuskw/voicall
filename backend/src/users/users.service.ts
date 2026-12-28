import { HttpException, Injectable } from '@nestjs/common';
import { InjectRepository } from '@nestjs/typeorm';
import { In, Repository } from 'typeorm';
import { Device } from '../auth/device.entity';
import { User } from '../auth/user.entity';
import { Block } from './block.entity';
import { Report } from './report.entity';

@Injectable()
export class UsersService {
  constructor(
    @InjectRepository(Block) private blocks: Repository<Block>,
    @InjectRepository(Report) private reports: Repository<Report>,
    @InjectRepository(User) private users: Repository<User>,
    @InjectRepository(Device) private devices: Repository<Device>,
  ) {}

  async block(blockerId: string, blockedId: string) {
    if (blockerId === blockedId) throw new HttpException('Cannot block self', 400);
    const exists = await this.blocks.findOne({ where: { blockerId, blockedId } });
    if (!exists) {
      await this.blocks.save(this.blocks.create({ blockerId, blockedId }));
    }
    return { ok: true };
  }

  async unblock(blockerId: string, blockedId: string) {
    await this.blocks.delete({ blockerId, blockedId });
    return { ok: true };
  }

  async listBlocked(blockerId: string) {
    const blocks = await this.blocks.find({
      where: { blockerId },
      order: { createdAt: 'DESC' },
    });
    if (blocks.length === 0) return [];
    const ids = blocks.map((b) => b.blockedId);
    const users = await this.users.find({ where: { id: In(ids) } });
    const map = new Map(users.map((u) => [u.id, u]));
    return blocks.map((b) => {
      const u = map.get(b.blockedId);
      return {
        id: b.blockedId,
        name: u?.name ?? 'Unknown',
        phone: u?.phone ?? '',
        blockedAt: b.createdAt,
      };
    });
  }

  async report(reporterId: string, reportedId: string, reason: string) {
    if (reporterId === reportedId) throw new HttpException('Cannot report self', 400);
    await this.reports.save(
      this.reports.create({
        reporterId,
        reportedId,
        reason: reason || 'unspecified',
      }),
    );
    return { ok: true };
  }

  async deleteAccount(userId: string) {
    const user = await this.users.findOne({ where: { id: userId } });
    if (!user) throw new HttpException('User not found', 404);

    // Anonymize — keep row so call history for other users still resolves
    user.name = 'Deleted user';
    user.phone = `deleted_${userId}`;
    user.photoUrl = undefined;
    user.phoneVerified = false;
    await this.users.save(user);

    // No more pushes
    await this.devices.delete({ userId });

    // Remove all block relationships
    await this.blocks.delete({ blockerId: userId });
    await this.blocks.delete({ blockedId: userId });

    return { ok: true };
  }
}