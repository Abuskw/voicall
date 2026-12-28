
import { JwtAuthGuard } from '../auth/jwt-auth.guard';
import { CallsService } from './calls.service';
import { Body, Controller, Get, Param, Post, Query, Req, UseGuards } from '@nestjs/common';
import { Throttle } from '@nestjs/throttler';
@Controller('calls')
@UseGuards(JwtAuthGuard)
export class CallsController {
  constructor(private calls: CallsService) {}
@Throttle({ default: { limit: 5, ttl: 60_000 } })
  @Post('invite')
  invite(@Req() req: any, @Body() body: { calleeUserId: string }) {
    return this.calls.invite(req.userId, body.calleeUserId);
  }

  @Post(':id/accept')
  accept(@Req() req: any, @Param('id') id: string) {
    return this.calls.accept(req.userId, id);
  }

  @Post(':id/decline')
  decline(@Req() req: any, @Param('id') id: string) {
    return this.calls.decline(req.userId, id);
  }

  @Post(':id/end')
  end(@Req() req: any, @Param('id') id: string) {
    return this.calls.end(req.userId, id);
  }

  @Post(':id/heartbeat')
  heartbeat(@Req() req: any, @Param('id') id: string) {
    return this.calls.heartbeat(req.userId, id);
  }
  
  @Throttle({ default: { limit: 60, ttl: 60_000 } })
@Post(':id/signal')
sendSignal(
  @Req() req: any,
  @Param('id') id: string,
  @Body() body: { type: string; payload: string },
) {
  return this.calls.sendSignal(req.userId, id, body.type, body.payload);
}

@Get(':id/signal')
getSignals(
  @Req() req: any,
  @Param('id') id: string,
  @Query('since') since?: string,
) {
  return this.calls.getSignals(req.userId, id, since);
}
@Get('history')
history(@Req() req: any) {
  return this.calls.history(req.userId);
}
  @Get(':id')
  getState(@Req() req: any, @Param('id') id: string) {
    return this.calls.getState(req.userId, id);
  }
}