import { Body, Controller, Delete, Get, Param, Post, Req, UseGuards } from '@nestjs/common';
import { JwtAuthGuard } from '../auth/jwt-auth.guard';
import { UsersService } from './users.service';
import { Throttle } from '@nestjs/throttler';
@Controller('users')
@UseGuards(JwtAuthGuard)
export class UsersController {
  constructor(private users: UsersService) {}

  @Delete('me')
  deleteMe(@Req() req: any) {
    return this.users.deleteAccount(req.userId);
  }

  @Get('blocked')
  listBlocked(@Req() req: any) {
    return this.users.listBlocked(req.userId);
  }

  @Post(':id/block')
  block(@Req() req: any, @Param('id') id: string) {
    return this.users.block(req.userId, id);
  }
@Throttle({ default: { limit: 3, ttl: 60_000 } })
  @Delete(':id/block')
  unblock(@Req() req: any, @Param('id') id: string) {
    return this.users.unblock(req.userId, id);
  }
@Throttle({ default: { limit: 5, ttl: 60_000 } }) 
  @Post(':id/report')
  report(
    @Req() req: any,
    @Param('id') id: string,
    @Body() body: { reason?: string },
  ) {
    return this.users.report(req.userId, id, body.reason ?? 'unspecified');
  }
}