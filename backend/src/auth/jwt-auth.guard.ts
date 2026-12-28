import {
  CanActivate,
  ExecutionContext,
  Injectable,
  UnauthorizedException,
} from '@nestjs/common';
import { JwtService } from '@nestjs/jwt';
import { InjectRepository } from '@nestjs/typeorm';
import { Repository } from 'typeorm';
import { User } from './user.entity';

@Injectable()
export class JwtAuthGuard implements CanActivate {
  constructor(
    private jwt: JwtService,
    @InjectRepository(User) private users: Repository<User>,
  ) {}

  async canActivate(context: ExecutionContext): Promise<boolean> {
    const req = context.switchToHttp().getRequest();
    const auth = req.headers['authorization'] as string | undefined;
    if (!auth || !auth.startsWith('Bearer ')) {
      throw new UnauthorizedException('Missing token');
    }
    const token = auth.slice(7);
    let payload: { sub?: string; sid?: string; purpose?: string };
    try {
      payload = this.jwt.verify(token);
    } catch {
      throw new UnauthorizedException('Invalid token');
    }

    if (payload.purpose) {
      throw new UnauthorizedException('Temporary token not allowed');
    }
    if (!payload.sub) throw new UnauthorizedException('Invalid token');

    const user = await this.users.findOne({ where: { id: payload.sub } });
    if (
      !user ||
      (user.sessionId !== null && payload.sid !== user.sessionId) ||
      (user.sessionId === null && payload.sid !== undefined)
    ) {
      throw new UnauthorizedException('Session is no longer active');
    }

    req.userId = payload.sub;
    return true;
  }
}