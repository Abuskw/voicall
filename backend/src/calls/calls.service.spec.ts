import { ConflictException } from '@nestjs/common';
import type { Repository } from 'typeorm';
import type { Device } from '../auth/device.entity';
import { User } from '../auth/user.entity';
import type { EventsGateway } from '../events/events.gateway';
import type { Block } from '../users/block.entity';
import type { Call } from './call.entity';
import { CallsService } from './calls.service';
import type { SignallingMessage } from './signalling.entity';

function createService(options: {
  activeCalls?: Partial<Call>[];
  currentCall?: Partial<Call>;
}) {
  const activeCalls = (options.activeCalls ?? []) as Call[];
  const currentCall = options.currentCall as Call | undefined;
  const userRecords = new Map(
    ['caller', 'callee', 'other'].map((id) => [id, Object.assign(new User(), { id })]),
  );
  const userRepository = {
    findOne: jest.fn(async ({ where }: { where: { id: string } }) =>
      userRecords.get(where.id) ?? null,
    ),
  };
  const callRepository = {
    create: jest.fn((input) => input),
    find: jest.fn().mockResolvedValue(activeCalls),
    findOne: jest.fn(async () => currentCall ?? null),
    save: jest.fn(async (call) => ({ id: 'new-call', ...call })),
    update: jest.fn().mockResolvedValue({ affected: 1 }),
  };
  const manager = {
    getRepository: jest.fn((entity: unknown) =>
      entity === User ? userRepository : callRepository,
    ),
  };
  const callRepositoryWithTransaction = {
    ...callRepository,
    manager: {
      transaction: jest.fn(
        async (work: (transactionManager: typeof manager) => Promise<unknown>) =>
          work(manager),
      ),
    },
  };
  const devices = { findOne: jest.fn().mockResolvedValue({ fcmToken: 'token' }) };
  const users = {
    findOne: jest.fn(async ({ where }: { where: { id: string } }) =>
      userRecords.get(where.id) ?? null,
    ),
  };
  const blocks = { findOne: jest.fn().mockResolvedValue(null) };
  const events = { emitToUser: jest.fn() };
  const service = new CallsService(
    devices as unknown as Repository<Device>,
    users as unknown as Repository<User>,
    callRepositoryWithTransaction as unknown as Repository<Call>,
    {} as Repository<SignallingMessage>,
    blocks as unknown as Repository<Block>,
    events as unknown as EventsGateway,
  );

  return { service, callRepository, devices, events, userRepository };
}

describe('CallsService invite busy handling', () => {
  it('rejects a new caller when the callee is already in a call with someone else', async () => {
    const { service, callRepository } = createService({
      activeCalls: [
        {
          id: 'existing-call',
          callerId: 'other',
          calleeId: 'callee',
          state: 'accepted',
        },
      ],
    });

    await expect(service.invite('caller', 'callee')).rejects.toMatchObject({
      response: {
        code: 'OTHER_BUSY',
        message: 'This person is already on a call.',
      },
      status: 409,
    });
    expect(callRepository.save).not.toHaveBeenCalled();
  });

  it('serializes invite validation by locking both participant rows', async () => {
    const { service, userRepository } = createService({
      activeCalls: [
        {
          id: 'existing-call',
          callerId: 'caller',
          calleeId: 'other',
          state: 'ringing',
        },
      ],
    });

    await expect(service.invite('caller', 'callee')).rejects.toBeInstanceOf(
      ConflictException,
    );
    expect(userRepository.findOne).toHaveBeenCalledWith({
      where: { id: 'callee' },
      lock: { mode: 'pessimistic_write' },
    });
    expect(userRepository.findOne).toHaveBeenCalledWith({
      where: { id: 'caller' },
      lock: { mode: 'pessimistic_write' },
    });
  });
});

describe('CallsService reconnect lifecycle', () => {
  it('marks a call reconnecting after a participant misses heartbeats', async () => {
    const now = Date.now();
    const { service, callRepository, events } = createService({
      activeCalls: [
        {
          id: 'active-call',
          callerId: 'caller',
          calleeId: 'callee',
          state: 'accepted',
          startedAt: new Date(now - 60_000),
          acceptedAt: new Date(now - 60_000),
          callerLastSeenAt: new Date(now - 20_000),
          calleeLastSeenAt: new Date(now - 2_000),
        },
      ],
      currentCall: {
        id: 'active-call',
        callerId: 'caller',
        calleeId: 'callee',
        state: 'accepted',
      },
    });

    await service.expireStaleCalls();

    expect(callRepository.update).toHaveBeenCalledWith(
      { id: 'active-call', state: 'accepted' },
      { state: 'reconnecting' },
    );
    expect(events.emitToUser).toHaveBeenCalledWith(
      'caller',
      'call:state',
      { callId: 'active-call', state: 'reconnecting' },
    );
  });

  it('ends a call when a participant has been disconnected beyond the grace period', async () => {
    const now = Date.now();
    const { service, callRepository, events } = createService({
      activeCalls: [
        {
          id: 'active-call',
          callerId: 'caller',
          calleeId: 'callee',
          state: 'reconnecting',
          startedAt: new Date(now - 60_000),
          acceptedAt: new Date(now - 60_000),
          callerLastSeenAt: new Date(now - 35_000),
          calleeLastSeenAt: new Date(now - 2_000),
        },
      ],
      currentCall: {
        id: 'active-call',
        callerId: 'caller',
        calleeId: 'callee',
        state: 'reconnecting',
      },
    });

    await service.expireStaleCalls();

    expect(callRepository.update).toHaveBeenCalledWith(
      { id: 'active-call', state: expect.anything() },
      {
        state: 'ended',
        endedAt: expect.any(Date),
        endReason: 'connection_lost',
      },
    );
    expect(events.emitToUser).toHaveBeenCalledWith(
      'callee',
      'call:state',
      {
        callId: 'active-call',
        state: 'ended',
        reason: 'connection_lost',
      },
    );
  });
});
