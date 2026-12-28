
import { InjectRepository } from '@nestjs/typeorm';

import { getMessaging } from 'firebase-admin/messaging';
import { Device } from '../auth/device.entity';
import { User } from '../auth/user.entity';
import { Call } from './call.entity';
import {
  ConflictException,
  HttpException,
  Injectable,
  Logger,
  OnModuleDestroy,
  OnModuleInit,
} from '@nestjs/common';
import { SignallingMessage } from './signalling.entity';
import { In, Repository } from 'typeorm';
import type { EntityManager } from 'typeorm';
import { Block } from '../users/block.entity';
import { EventsGateway } from '../events/events.gateway';

const RING_TIMEOUT_MS = 45_000;
const HEARTBEAT_INTERVAL_MS = 10_000;
const RECONNECTING_AFTER_MS = HEARTBEAT_INTERVAL_MS * 1.5;
const CONNECTION_LOST_AFTER_MS = HEARTBEAT_INTERVAL_MS * 3;
const ACTIVE_CALL_STATES = ['ringing', 'accepted', 'reconnecting'];

@Injectable()
export class CallsService implements OnModuleInit, OnModuleDestroy {
  private readonly log = new Logger(CallsService.name);
  private expiryTimer?: ReturnType<typeof setInterval>;

  onModuleInit() {
    this.expiryTimer = setInterval(() => {
      this.expireStaleCalls().catch((e) =>
        this.log.error(`Timeout job failed: ${e.message}`),
      );
    }, 5_000);
  }

  onModuleDestroy() {
    if (this.expiryTimer) clearInterval(this.expiryTimer);
  }
async sendSignal(
  userId: string,
  callId: string,
  type: string,
  payload: string,
) {
  const call = await this.getCall(callId);
  if (call.callerId !== userId && call.calleeId !== userId) {
    throw new HttpException('Not your call', 403);
  }
  if (!['accepted', 'reconnecting', 'ringing'].includes(call.state)) {
    throw new HttpException('Call not active', 400);
  }

  await this.signals.save(
    this.signals.create({ callId, fromUserId: userId, type, payload }),
  );
  const otherId = call.callerId === userId ? call.calleeId : call.callerId;
this.events.emitToUser(otherId, 'call:signal', { type, payload });
  return { ok: true };
}
async history(userId: string) {
  const calls = await this.calls.find({
    where: [
      { callerId: userId },
      { calleeId: userId },
    ],
    order: { startedAt: 'DESC' },
    take: 50,
  });

  if (calls.length === 0) return [];

  const otherIds = Array.from(
    new Set(
      calls.map((c) => (c.callerId === userId ? c.calleeId : c.callerId)),
    ),
  );
  const users = await this.users.find({ where: { id: In(otherIds) } });
  const userMap = new Map(users.map((u) => [u.id, u]));

  return calls.map((c) => {
    const isOutgoing = c.callerId === userId;
    const otherId = isOutgoing ? c.calleeId : c.callerId;
    const other = userMap.get(otherId);
  return {
  id: c.id,
  callerId: c.callerId,
  calleeId: c.calleeId,
  state: c.state,
  startedAt: c.startedAt,
  endedAt: c.endedAt,
  durationSeconds: c.acceptedAt
    ? Math.max(0, Math.round(((c.endedAt?.getTime() ?? Date.now()) - c.acceptedAt.getTime()) / 1000))
    : 0,
  isOutgoing,
  otherId,
  otherName: other?.name ?? 'Unknown',
  otherPhotoUrl: other?.photoUrl ?? null,   // ← add this line
};
  });
}

async getSignals(userId: string, callId: string, since?: string) {
  const call = await this.getCall(callId);
  if (call.callerId !== userId && call.calleeId !== userId) {
    throw new HttpException('Not your call', 403);
  }

  const qb = this.signals
    .createQueryBuilder('s')
    .where('s.callId = :callId', { callId })
    .andWhere('s.fromUserId != :userId', { userId })
    .orderBy('s.createdAt', 'ASC');

  if (since) {
    qb.andWhere('s.createdAt > :since', { since: new Date(Number(since)) });
  }

  const messages = await qb.getMany();
  return messages.map((m) => ({
    type: m.type,
    payload: m.payload,
    createdAt: m.createdAt.getTime(),
  }));
}

  constructor(
  @InjectRepository(Device) private devices: Repository<Device>,
  @InjectRepository(User) private users: Repository<User>,
  @InjectRepository(Call) private calls: Repository<Call>,
  @InjectRepository(SignallingMessage) private signals: Repository<SignallingMessage>,
  @InjectRepository(Block) private blocks: Repository<Block>,
  private events: EventsGateway,
) {}

  async invite(callerUserId: string, calleeUserId: string) {
    if (callerUserId === calleeUserId) {
      throw new HttpException('Cannot call yourself', 400);
    }
    const caller = await this.users.findOne({ where: { id: callerUserId } });
    const callee = await this.users.findOne({ where: { id: calleeUserId } });
    if (!caller || !callee) throw new HttpException('User not found', 404);
    const blockExists = await this.blocks.findOne({
  where: [
    { blockerId: callerUserId, blockedId: calleeUserId },
    { blockerId: calleeUserId, blockedId: callerUserId },
  ],
});
if (blockExists) {
  throw new HttpException('Cannot call this user', 403);
}

    const calleeDevice = await this.devices.findOne({ where: { userId: calleeUserId } });
    if (!calleeDevice) throw new HttpException('Callee has no device', 404);

    const call = await this.calls.manager.transaction(async (manager) => {
      const participantIds = [callerUserId, calleeUserId];
      await this.lockUsers(manager, participantIds);

      const activeCalls = await this.findActiveCalls(manager, participantIds);
      if (this.userHasActiveCall(activeCalls, callerUserId)) {
        throw new ConflictException({
          code: 'SELF_BUSY',
          message: 'You are already on a call.',
        });
      }
      if (this.userHasActiveCall(activeCalls, calleeUserId)) {
        throw new ConflictException({
          code: 'OTHER_BUSY',
          message: 'This person is already on a call.',
        });
      }

      const calls = manager.getRepository(Call);
      return calls.save(
        calls.create({
          callerId: callerUserId,
          calleeId: calleeUserId,
          state: 'ringing',
        }),
      );
    });

  const expiresAt = Date.now() + 45_000;
await this.push(calleeDevice.fcmToken, {
    type: 'incoming_call',
    callId: call.id,
    callerUserId,
    callerName: caller.name ?? 'Unknown',
     callerPhotoUrl: caller.photoUrl ?? '', 
    expiresAt: String(expiresAt),
    
});
this.events.emitToUser(calleeUserId, 'call:incoming', {
  callId: call.id,
  callerUserId,
  callerName: caller.name ?? 'Unknown',
  callerPhotoUrl: caller.photoUrl ?? '',
  expiresAt,
});
 return {
  ok: true,
  callId: call.id,
  calleeName: callee.name ?? 'Unknown',
  calleeUserId,
  calleePhotoUrl: callee.photoUrl ?? null,   // ← add
};
  }

  async accept(userId: string, callId: string) {
    const result = await this.calls.manager.transaction(async (manager) => {
      const calls = manager.getRepository(Call);
      const call = await calls.findOne({
        where: { id: callId },
        lock: { mode: 'pessimistic_write' },
      });
      if (!call) throw new HttpException('Call not found', 404);
      if (call.calleeId !== userId) throw new HttpException('Not your call', 403);
      if (call.state === 'accepted' || call.state === 'reconnecting') {
        return { call, changed: false };
      }
      if (call.state !== 'ringing') {
        throw new HttpException('Call not ringing', 400);
      }

      const participantIds = [call.callerId, call.calleeId];
      await this.lockUsers(manager, participantIds);
      const activeCalls = await this.findActiveCalls(manager, participantIds);
      const conflictingCall = activeCalls.find((active) => active.id !== call.id);
      if (conflictingCall) {
        const selfBusy = this.userHasActiveCall(
          activeCalls.filter((active) => active.id !== call.id),
          userId,
        );
        throw new ConflictException({
          code: selfBusy ? 'SELF_BUSY' : 'OTHER_BUSY',
          message: selfBusy
            ? 'You are already on a call.'
            : 'This person is already on a call.',
        });
      }

      const now = new Date();
      await calls.update(
        { id: call.id, state: 'ringing' },
        {
          state: 'accepted',
          acceptedAt: now,
          callerLastSeenAt: now,
          calleeLastSeenAt: now,
          endReason: null,
        },
      );
      return {
        call: Object.assign({}, call, {
          state: 'accepted',
          acceptedAt: now,
          callerLastSeenAt: now,
          calleeLastSeenAt: now,
          endReason: null,
        }),
        changed: true,
      };
    });
    const { call } = result;
    if (result.changed) this.emitCallState(call, 'accepted');

    const callerDevice = await this.devices.findOne({ where: { userId: call.callerId } });
    if (callerDevice) {
      await this.push(callerDevice.fcmToken, {
        type: 'call_update',
        callId: call.id,
        state: 'accepted',
      });
    }
    return { ok: true, callId: call.id, state: call.state };
  }

  async decline(userId: string, callId: string) {
    const call = await this.calls.manager.transaction(async (manager) => {
      const calls = manager.getRepository(Call);
      const current = await calls.findOne({
        where: { id: callId },
        lock: { mode: 'pessimistic_write' },
      });
      if (!current) throw new HttpException('Call not found', 404);
      if (current.calleeId !== userId) {
        throw new HttpException('Not your call', 403);
      }
      if (current.state !== 'ringing') {
        throw new HttpException('Call not ringing', 400);
      }
      const now = new Date();
      await calls.update(
        { id: current.id, state: 'ringing' },
        { state: 'declined', endedAt: now, endReason: 'declined' },
      );
      return Object.assign({}, current, {
        state: 'declined',
        endedAt: now,
        endReason: 'declined',
      });
    });
    this.emitCallState(call, 'declined');

    const callerDevice = await this.devices.findOne({ where: { userId: call.callerId } });
    if (callerDevice) {
      await this.push(callerDevice.fcmToken, {
        type: 'call_update',
        callId: call.id,
        state: 'declined',
      });
    }
    return { ok: true, callId: call.id, state: call.state };
  }

  async end(userId: string, callId: string) {
    const result = await this.calls.manager.transaction(async (manager) => {
      const calls = manager.getRepository(Call);
      const call = await calls.findOne({
        where: { id: callId },
        lock: { mode: 'pessimistic_write' },
      });
      if (!call) throw new HttpException('Call not found', 404);
      if (call.callerId !== userId && call.calleeId !== userId) {
        throw new HttpException('Not your call', 403);
      }
      if (['ended', 'declined', 'missed'].includes(call.state)) {
        return { call, changed: false };
      }

      const now = new Date();
      await calls.update(
        { id: call.id, state: In(ACTIVE_CALL_STATES) },
        { state: 'ended', endedAt: now, endReason: 'user_ended' },
      );
      return {
        call: Object.assign({}, call, {
          state: 'ended',
          endedAt: now,
          endReason: 'user_ended',
        }),
        changed: true,
      };
    });
    const { call } = result;
    if (!result.changed) {
      return { ok: true, callId: call.id, state: call.state };
    }
    this.emitCallState(call, 'ended', call.endReason);

    const otherId = call.callerId === userId ? call.calleeId : call.callerId;
    const otherDevice = await this.devices.findOne({ where: { userId: otherId } });
    if (otherDevice) {
      await this.push(otherDevice.fcmToken, {
        type: 'call_update',
        callId: call.id,
        state: 'ended',
        reason: call.endReason ?? '',
      });
    }
    return { ok: true, callId: call.id, state: call.state };
  }

  async heartbeat(userId: string, callId: string) {
    const result = await this.calls.manager.transaction(async (manager) => {
      const calls = manager.getRepository(Call);
      const call = await calls.findOne({
        where: { id: callId },
        lock: { mode: 'pessimistic_write' },
      });
      if (!call) throw new HttpException('Call not found', 404);
      if (call.callerId !== userId && call.calleeId !== userId) {
        throw new HttpException('Not your call', 403);
      }
      if (call.state !== 'accepted' && call.state !== 'reconnecting') {
        throw new ConflictException({
          code: 'CALL_NOT_ACTIVE',
          message: 'Call is no longer active.',
        });
      }

      const now = new Date();
      const lastSeen =
        userId === call.callerId
          ? call.callerLastSeenAt ?? now
          : call.calleeLastSeenAt ?? now;
      if (now.getTime() - lastSeen.getTime() >= CONNECTION_LOST_AFTER_MS) {
        await calls.update(
          { id: call.id, state: In(['accepted', 'reconnecting']) },
          {
            state: 'ended',
            endedAt: now,
            endReason: 'connection_lost',
          },
        );
        return {
          call: Object.assign({}, call, {
            state: 'ended',
            endedAt: now,
            endReason: 'connection_lost',
          }),
          state: 'ended',
          changed: true,
        };
      }

      const heartbeatUpdate =
        userId === call.callerId
          ? { callerLastSeenAt: now }
          : { calleeLastSeenAt: now };
      await calls.update({ id: call.id }, heartbeatUpdate);
      const updatedCall = Object.assign({}, call, heartbeatUpdate);
      const oldestLastSeen = Math.min(
        updatedCall.callerLastSeenAt?.getTime() ?? now.getTime(),
        updatedCall.calleeLastSeenAt?.getTime() ?? now.getTime(),
      );
      const staleFor = now.getTime() - oldestLastSeen;
      if (staleFor >= CONNECTION_LOST_AFTER_MS) {
        await calls.update(
          { id: call.id, state: In(['accepted', 'reconnecting']) },
          {
            state: 'ended',
            endedAt: now,
            endReason: 'connection_lost',
          },
        );
        return {
          call: Object.assign({}, updatedCall, {
            state: 'ended',
            endedAt: now,
            endReason: 'connection_lost',
          }),
          state: 'ended',
          changed: true,
        };
      }
      const reconnecting = staleFor >= RECONNECTING_AFTER_MS;

      if (reconnecting && call.state === 'accepted') {
        await calls.update({ id: call.id, state: 'accepted' }, { state: 'reconnecting' });
        return {
          call: Object.assign({}, updatedCall, { state: 'reconnecting' }),
          state: 'reconnecting',
          changed: true,
        };
      }
      if (!reconnecting && call.state === 'reconnecting') {
        await calls.update({ id: call.id, state: 'reconnecting' }, { state: 'accepted' });
        return {
          call: Object.assign({}, updatedCall, { state: 'accepted' }),
          state: 'accepted',
          changed: true,
        };
      }
      return { call: updatedCall, state: call.state, changed: false };
    });

    if (result.changed) {
      this.emitCallState(result.call, result.state, result.call.endReason);
      if (result.state === 'ended') {
        await this.pushCallUpdateToParticipants(
          result.call,
          'ended',
          result.call.endReason,
        );
      }
    }
    return {
      ok: true,
      callId: result.call.id,
      state: result.state,
      endReason: result.call.endReason ?? null,
    };
  }

  async getState(userId: string, callId: string) {
    const call = await this.getCall(callId);
    if (call.callerId !== userId && call.calleeId !== userId) {
      throw new HttpException('Not your call', 403);
    }
    return {
      ok: true,
      callId: call.id,
      state: call.state,
      callerId: call.callerId,
      calleeId: call.calleeId,
      startedAt: call.startedAt,
      acceptedAt: call.acceptedAt,
      endedAt: call.endedAt,
      endReason: call.endReason ?? null,
    };
  }

  // Called every 5s by a timer
  async expireStaleCalls() {
    const calls = await this.calls.find({
      where: { state: In(ACTIVE_CALL_STATES) },
    });

    for (const candidate of calls) {
      const result = await this.calls.manager.transaction(async (manager) => {
        const repository = manager.getRepository(Call);
        const call = await repository.findOne({
          where: { id: candidate.id },
          lock: { mode: 'pessimistic_write' },
        });
        if (!call || !ACTIVE_CALL_STATES.includes(call.state)) return null;

        const now = new Date();
        if (
          call.state === 'ringing' &&
          now.getTime() - call.startedAt.getTime() >= RING_TIMEOUT_MS
        ) {
          await repository.update(
            { id: call.id, state: 'ringing' },
            { state: 'missed', endedAt: now, endReason: 'no_answer' },
          );
          return {
            call: Object.assign({}, call, {
              state: 'missed',
              endedAt: now,
              endReason: 'no_answer',
            }),
            state: 'missed',
          };
        }
        if (call.state === 'ringing') return null;

        const callerLastSeen = call.callerLastSeenAt ?? now;
        const calleeLastSeen = call.calleeLastSeenAt ?? now;
        if (!call.callerLastSeenAt || !call.calleeLastSeenAt) {
          await repository.update(
            { id: call.id },
            {
              callerLastSeenAt: callerLastSeen,
              calleeLastSeenAt: calleeLastSeen,
            },
          );
        }

        const oldestLastSeen = Math.min(
          callerLastSeen.getTime(),
          calleeLastSeen.getTime(),
        );
        const staleFor = now.getTime() - oldestLastSeen;
        if (staleFor >= CONNECTION_LOST_AFTER_MS) {
          await repository.update(
            { id: call.id, state: In(['accepted', 'reconnecting']) },
            { state: 'ended', endedAt: now, endReason: 'connection_lost' },
          );
          return {
            call: Object.assign({}, call, {
              callerLastSeenAt: callerLastSeen,
              calleeLastSeenAt: calleeLastSeen,
              state: 'ended',
              endedAt: now,
              endReason: 'connection_lost',
            }),
            state: 'ended',
          };
        }
        if (staleFor >= RECONNECTING_AFTER_MS && call.state === 'accepted') {
          await repository.update({ id: call.id, state: 'accepted' }, { state: 'reconnecting' });
          return {
            call: Object.assign({}, call, {
              callerLastSeenAt: callerLastSeen,
              calleeLastSeenAt: calleeLastSeen,
              state: 'reconnecting',
            }),
            state: 'reconnecting',
          };
        }
        if (staleFor < RECONNECTING_AFTER_MS && call.state === 'reconnecting') {
          await repository.update({ id: call.id, state: 'reconnecting' }, { state: 'accepted' });
          return {
            call: Object.assign({}, call, {
              callerLastSeenAt: callerLastSeen,
              calleeLastSeenAt: calleeLastSeen,
              state: 'accepted',
            }),
            state: 'accepted',
          };
        }
        return null;
      });

      if (!result) continue;
      this.emitCallState(result.call, result.state, result.call.endReason);
      if (result.state === 'missed') {
        this.log.log(`Call ${result.call.id} missed (timeout)`);
        await this.pushCallUpdateToParticipants(result.call, 'missed');
      } else if (result.state === 'ended') {
        this.log.log(`Call ${result.call.id} ended (connection lost)`);
        await this.pushCallUpdateToParticipants(
          result.call,
          'ended',
          result.call.endReason,
        );
      }
    }
  }

  private async lockUsers(manager: EntityManager, userIds: string[]) {
    const users = manager.getRepository(User);
    for (const id of [...new Set(userIds)].sort()) {
      const user = await users.findOne({
        where: { id },
        lock: { mode: 'pessimistic_write' },
      });
      if (!user) throw new HttpException('User not found', 404);
    }
  }

  private findActiveCalls(manager: EntityManager, userIds: string[]) {
    const calls = manager.getRepository(Call);
    const ids = [...new Set(userIds)];
    return calls.find({
      where: [
        { callerId: In(ids), state: In(ACTIVE_CALL_STATES) },
        { calleeId: In(ids), state: In(ACTIVE_CALL_STATES) },
      ],
    });
  }

  private userHasActiveCall(calls: Call[], userId: string) {
    return calls.some(
      (call) => call.callerId === userId || call.calleeId === userId,
    );
  }

  private emitCallState(call: Call, state: string, reason?: string | null) {
    const data = { callId: call.id, state, ...(reason ? { reason } : {}) };
    this.events.emitToUser(call.callerId, 'call:state', data);
    this.events.emitToUser(call.calleeId, 'call:state', data);
  }

  private async pushCallUpdateToParticipants(
    call: Call,
    state: string,
    reason?: string | null,
  ) {
    const data = {
      type: 'call_update',
      callId: call.id,
      state,
      ...(reason ? { reason } : {}),
    };
    const users = [...new Set([call.callerId, call.calleeId])];
    await Promise.all(
      users.map(async (userId) => {
        const device = await this.devices.findOne({ where: { userId } });
        if (device) await this.push(device.fcmToken, data);
      }),
    );
  }

  private async getCall(callId: string) {
    const call = await this.calls.findOne({ where: { id: callId } });
    if (!call) throw new HttpException('Call not found', 404);
    return call;
  }

  private async push(token: string, data: Record<string, string>) {
    try {
      await getMessaging().send({
        token,
        android: { priority: 'high' },
        data,
      });
    } catch (e: any) {
      this.log.error(`FCM send failed: ${e.message}`);
    }
  }
}