import {
  Column, CreateDateColumn, Entity, Index, PrimaryGeneratedColumn,
} from 'typeorm';

@Entity('signalling_messages')
@Index('IDX_signals_call_created', ['callId', 'createdAt'])
@Index('IDX_signals_call_user_created', ['callId', 'fromUserId', 'createdAt'])
export class SignallingMessage {
  @PrimaryGeneratedColumn('uuid') id: string;

  @Column() callId: string;
  @Column() fromUserId: string;

  // 'offer' | 'answer' | 'ice'
  @Column() type: string;

  // JSON string — the backend never parses this
  @Column({ type: 'text' }) payload: string;

  @CreateDateColumn() createdAt: Date;
}