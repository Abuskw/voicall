import { UnauthorizedException } from '@nestjs/common';
import type { ExecutionContext } from '@nestjs/common';
import type { JwtService } from '@nestjs/jwt';
import type { Repository } from 'typeorm';
import { JwtAuthGuard } from './jwt-auth.guard';
import { User } from './user.entity';

describe('JwtAuthGuard session validation', () => {
  const createContext = () => {
    const request: {
      headers: { authorization: string };
      userId?: string;
    } = { headers: { authorization: 'Bearer access-token' } };
    const context = {
      switchToHttp: () => ({ getRequest: () => request }),
    } as ExecutionContext;
    return { context, request };
  };

  it('accepts a token with the current session ID', async () => {
    const jwt = { verify: jest.fn().mockReturnValue({ sub: 'user-id', sid: 'current' }) };
    const user = Object.assign(new User(), {
      id: 'user-id',
      sessionId: 'current',
    });
    const users = { findOne: jest.fn().mockResolvedValue(user) };
    const guard = new JwtAuthGuard(
      jwt as unknown as JwtService,
      users as unknown as Repository<User>,
    );
    const { context, request } = createContext();

    await expect(guard.canActivate(context)).resolves.toBe(true);
    expect(request.userId).toBe('user-id');
  });

  it('rejects a token after its session ID has been replaced', async () => {
    const jwt = { verify: jest.fn().mockReturnValue({ sub: 'user-id', sid: 'old' }) };
    const user = Object.assign(new User(), {
      id: 'user-id',
      sessionId: 'current',
    });
    const users = { findOne: jest.fn().mockResolvedValue(user) };
    const guard = new JwtAuthGuard(
      jwt as unknown as JwtService,
      users as unknown as Repository<User>,
    );

    await expect(guard.canActivate(createContext().context)).rejects.toThrow(
      UnauthorizedException,
    );
  });
});
