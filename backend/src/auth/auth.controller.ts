
import { AuthService } from './auth.service';
import { JwtAuthGuard } from './jwt-auth.guard';
import { Body, Controller, Delete, Get, Post, Req, UseGuards } from '@nestjs/common';
import { BadRequestException, UploadedFile, UseInterceptors } from '@nestjs/common';
import { FileInterceptor } from '@nestjs/platform-express';
import { memoryStorage } from 'multer';
import { Throttle } from '@nestjs/throttler';
@Controller('auth')
export class AuthController {
  constructor(private auth: AuthService) {}
@Throttle({ default: { limit: 5, ttl: 60_000 } })
  @Post('request-otp')
  requestOtp(@Body() body: { phone: string }) {
    return this.auth.requestOtp(body.phone);
  }
@Throttle({ default: { limit: 10, ttl: 60_000 } })   
  @Post('verify-otp')
  verifyOtp(@Body() body: { phone: string; pin: string }) {
    return this.auth.verifyOtp(body.phone, body.pin);
  }

  @UseGuards(JwtAuthGuard)
  @Post('profile')
  updateProfile(@Req() req: any, @Body() body: { name: string }) {
    return this.auth.updateProfile(req.userId, body.name);
  }

  @UseGuards(JwtAuthGuard)
@Post('devices')
registerDevice(
  @Req() req: any,
  @Body() body: {
    fcmToken: string;
    isLogin?: boolean;
    previousFcmToken?: string;
  },
) {
  return this.auth.registerDevice(
    req.userId,
    body.fcmToken,
    body.isLogin === true,
    body.previousFcmToken,
  );
}
@UseGuards(JwtAuthGuard)
@Delete('devices')
deleteDevice(@Req() req: any, @Body() body: { fcmToken: string }) {
  return this.auth.deleteDevice(req.userId, body.fcmToken);
}

  @UseGuards(JwtAuthGuard)
  @Get('users')
  listUsers(@Req() req: any) {
    return this.auth.listUsers(req.userId);
  }
@UseGuards(JwtAuthGuard)
@Post('contacts/match')
matchContacts(@Req() req: any, @Body() body: { phones?: unknown }) {
  return this.auth.matchContacts(req.userId, body?.phones);
}
@UseGuards(JwtAuthGuard)
@Get('me')
me(@Req() req: any) {
  return this.auth.me(req.userId);
}
@UseGuards(JwtAuthGuard)
@Throttle({ default: { limit: 10, ttl: 60_000 } })
@Post('avatar')
@UseInterceptors(FileInterceptor('file', {
  storage: memoryStorage(),
  limits: { fileSize: 2 * 1024 * 1024, files: 1, fields: 5 },
  fileFilter: (_req, file, callback) => {
    const allowed = new Set([
      'image/jpeg',
      'image/png',
      'image/webp',
    ]);
    if (!allowed.has(file.mimetype)) {
      return callback(new BadRequestException('Only JPEG, PNG, or WebP images are allowed'), false);
    }
    callback(null, true);
  },
}))
uploadAvatar(@Req() req: any, @UploadedFile() file: any) {
  if (!file) throw new BadRequestException('No file');
  return this.auth.uploadAvatar(req.userId, file);
}
}