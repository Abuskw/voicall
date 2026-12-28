import { Module } from '@nestjs/common';
import { ConfigModule, ConfigService } from '@nestjs/config';
import { JwtModule } from '@nestjs/jwt';
import { TypeOrmModule } from '@nestjs/typeorm';
import { Device } from '../auth/device.entity';
import { JwtAuthGuard } from '../auth/jwt-auth.guard';
import { User } from '../auth/user.entity';
import { EventsModule } from '../events/events.module';
import { Block } from '../users/block.entity';
import { Call } from './call.entity';
import { CallsController } from './calls.controller';
import { CallsService } from './calls.service';
import { SignallingMessage } from './signalling.entity';

@Module({
  imports: [
    TypeOrmModule.forFeature([Device, User, Call, SignallingMessage, Block]),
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
  controllers: [CallsController],
  providers: [CallsService, JwtAuthGuard],
})
export class CallsModule {}