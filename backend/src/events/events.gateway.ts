import { Injectable, Logger } from '@nestjs/common';
import { JwtService } from '@nestjs/jwt';
import { InjectRepository } from '@nestjs/typeorm';
import {
  OnGatewayConnection,
  OnGatewayDisconnect,
  WebSocketGateway,
  WebSocketServer,
} from '@nestjs/websockets';
import { Server, Socket } from 'socket.io';
import { Repository } from 'typeorm';
import { User } from '../auth/user.entity';

@Injectable()
@WebSocketGateway({
  cors: { origin: '*' },
})
export class EventsGateway implements OnGatewayConnection, OnGatewayDisconnect {
  @WebSocketServer()
  server: Server;

  private readonly log = new Logger(EventsGateway.name);
  private readonly sockets = new Map<string, Set<Socket>>();

  constructor(
    private jwt: JwtService,
    @InjectRepository(User) private users: Repository<User>,
  ) {}

  async handleConnection(client: Socket) {
    try {
      const auth = client.handshake.auth?.token as string | undefined;
      if (!auth || !auth.startsWith('Bearer ')) {
        this.log.warn(`Socket rejected — no token (${client.id})`);
        client.disconnect(true);
        return;
      }
      const payload = this.jwt.verify<{ sub?: string; sid?: string; purpose?: string }>(
        auth.slice(7),
      );
      if (payload.purpose) {
        this.log.warn(`Socket rejected — temporary token (${client.id})`);
        client.disconnect(true);
        return;
      }
      const userId = payload.sub;
      if (!userId) {
        this.log.warn(`Socket rejected — invalid subject (${client.id})`);
        client.disconnect(true);
        return;
      }
      const user = await this.users.findOne({ where: { id: userId } });
      if (
        !user ||
        (user.sessionId !== null && payload.sid !== user.sessionId) ||
        (user.sessionId === null && payload.sid !== undefined)
      ) {
        this.log.warn(`Socket rejected — inactive session (${client.id})`);
        client.disconnect(true);
        return;
      }
      client.data.userId = userId;

      let set = this.sockets.get(userId);
      if (!set) {
        set = new Set();
        this.sockets.set(userId, set);
      }
      set.add(client);

      this.log.log(`Connected: user ${userId} socket ${client.id} (${set.size} total)`);
      client.emit('connected', { userId });
    } catch (e: any) {
      this.log.warn(`Socket auth failed: ${e.message}`);
      client.disconnect(true);
    }
  }

  handleDisconnect(client: Socket) {
    const userId = client.data.userId as string | undefined;
    if (!userId) return;
    const set = this.sockets.get(userId);
    if (set) {
      set.delete(client);
      if (set.size === 0) this.sockets.delete(userId);
    }
    this.log.log(`Disconnected: user ${userId} socket ${client.id}`);
  }

  emitToUser(userId: string, event: string, data: any) {
    const set = this.sockets.get(userId);
    if (!set || set.size === 0) {
      this.log.debug(`No socket for user ${userId} — event ${event} dropped`);
      return;
    }
    set.forEach((socket) => socket.emit(event, data));
    this.log.debug(`Emitted ${event} to user ${userId} (${set.size} socket(s))`);
  }

  disconnectUser(userId: string) {
    const set = this.sockets.get(userId);
    if (!set || set.size === 0) return;
    set.forEach((socket) => {
      socket.emit('session:replaced');
      socket.disconnect(true);
    });
    this.sockets.delete(userId);
    this.log.log(`Disconnected all sockets for user ${userId}`);
  }
}