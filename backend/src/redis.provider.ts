import { Logger, Provider } from '@nestjs/common';
import Redis from 'ioredis';

export const REDIS = 'REDIS';

const logger = new Logger('RedisProvider');

export const RedisProvider: Provider = {
  provide: REDIS,
  useFactory: () => {
    const redis = new Redis(process.env.REDIS_URL as string);
    redis.on('error', (error: Error) => {
      logger.error('Redis connection error', error.stack);
    });
    return redis;
  },
};