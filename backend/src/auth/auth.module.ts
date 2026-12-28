import { Module } from '@nestjs/common';
import { ConfigModule, ConfigService } from '@nestjs/config';
import { JwtModule } from '@nestjs/jwt';
import { TypeOrmModule } from '@nestjs/typeorm';
import { EventsModule } from '../events/events.module';
import { RedisProvider } from '../redis.provider';
import { Block } from '../users/block.entity';
import { AuthController } from './auth.controller';
import { AuthService } from './auth.service';
import { Device } from './device.entity';
import { JwtAuthGuard } from './jwt-auth.guard';
import { TermiiService } from './termii.service';
import { User } from './user.entity';

@Module({
  imports: [
    TypeOrmModule.forFeature([User, Device, Block]),
    JwtModule.registerAsync({
      inject: [ConfigService],
      useFactory: (cfg: ConfigService) => ({
        secret: cfg.get<string>('JWT_SECRET') ?? 'dev-only',
        signOptions: { expiresIn: '30d' },
      }),
    }),
    ConfigModule,
    EventsModule,
  ],
  controllers: [AuthController],
  providers: [AuthService, TermiiService, RedisProvider, JwtAuthGuard],
})
export class AuthModule {}