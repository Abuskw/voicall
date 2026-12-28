import { FactoryProvider, Logger } from '@nestjs/common';
import { EventEmitter } from 'node:events';
import { RedisProvider } from './redis.provider';

jest.mock('ioredis', () => ({
  __esModule: true,
  default: jest.fn().mockImplementation(() => new EventEmitter()),
}));

describe('RedisProvider', () => {
  it('logs Redis connection errors instead of leaving them unhandled', () => {
    const previousUrl = process.env.REDIS_URL;
    process.env.REDIS_URL = 'rediss://redis.example.com';
    const loggerError = jest
      .spyOn(Logger.prototype, 'error')
      .mockImplementation(() => undefined);

    try {
      const redisFactory = (RedisProvider as FactoryProvider).useFactory;
      if (typeof redisFactory !== 'function') {
        throw new Error('RedisProvider must define a factory');
      }

      const redis = redisFactory();
      const error = new Error('Connection failed');
      redis.emit('error', error);

      expect(loggerError).toHaveBeenCalledWith(
        'Redis connection error',
        error.stack,
      );
    } finally {
      loggerError.mockRestore();
      if (previousUrl === undefined) {
        delete process.env.REDIS_URL;
      } else {
        process.env.REDIS_URL = previousUrl;
      }
    }
  });
});
