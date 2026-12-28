import { Column, CreateDateColumn, Entity, Index, PrimaryGeneratedColumn } from 'typeorm';

@Entity('blocks')
@Index('IDX_blocks_blocker_blocked', ['blockerId', 'blockedId'], { unique: true })
@Index('IDX_blocks_blocked_blocker', ['blockedId', 'blockerId'])
export class Block {
  @PrimaryGeneratedColumn('uuid') id: string;

  @Column() blockerId: string;
  @Column() blockedId: string;

  @CreateDateColumn() createdAt: Date;
}