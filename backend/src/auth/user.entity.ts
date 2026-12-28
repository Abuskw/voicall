import {
  Column,
  CreateDateColumn,
  Entity,
  PrimaryGeneratedColumn,
} from 'typeorm';

@Entity('users')
export class User {
  @PrimaryGeneratedColumn('uuid') id: string;

  @Column({ type: 'varchar', unique: true }) phone: string;

  @Column({ type: 'varchar', nullable: true }) sessionId: string | null;

  @Column({ type: 'varchar', nullable: true }) name?: string;

  @Column({ type: 'varchar', nullable: true }) photoUrl?: string;
  @Column({ type: 'boolean', default: false }) phoneVerified: boolean;

  @CreateDateColumn() createdAt: Date;
}