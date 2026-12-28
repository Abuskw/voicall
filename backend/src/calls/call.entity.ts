import {
  Column, CreateDateColumn, Entity, Index, PrimaryGeneratedColumn,
} from 'typeorm';

@Entity('calls')
@Index('IDX_calls_caller_started', ['callerId', 'startedAt'])
@Index('IDX_calls_callee_started', ['calleeId', 'startedAt'])
@Index('IDX_calls_state_started', ['state', 'startedAt'])
@Index('IDX_calls_participants_state', ['callerId', 'calleeId', 'state'])
@Index('IDX_calls_caller_state', ['callerId', 'state'])
@Index('IDX_calls_callee_state', ['calleeId', 'state'])
export class Call {
  @PrimaryGeneratedColumn('uuid') id: string;

  @Column() callerId: string;
  @Column() calleeId: string;

  // 'ringing' | 'accepted' | 'reconnecting' | 'declined' | 'missed' | 'ended'
  @Column({ default: 'ringing' }) state: string;

  @CreateDateColumn() startedAt: Date;

  @Column({ type: 'timestamptz', nullable: true }) acceptedAt?: Date;
  @Column({ type: 'timestamptz', nullable: true }) endedAt?: Date;
  @Column({ type: 'timestamptz', nullable: true }) callerLastSeenAt?: Date;
  @Column({ type: 'timestamptz', nullable: true }) calleeLastSeenAt?: Date;
  @Column({ type: 'varchar', nullable: true }) endReason?: string | null;
}