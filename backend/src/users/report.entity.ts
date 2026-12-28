import { Column, CreateDateColumn, Entity, PrimaryGeneratedColumn } from 'typeorm';

@Entity('reports')
export class Report {
  @PrimaryGeneratedColumn('uuid') id: string;

  @Column() reporterId: string;
  @Column() reportedId: string;
  @Column() reason: string;

  @CreateDateColumn() createdAt: Date;
}