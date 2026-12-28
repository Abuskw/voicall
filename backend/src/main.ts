import { NestFactory } from '@nestjs/core';
import { AppModule } from './app.module';
import { initializeApp, cert } from 'firebase-admin/app';
import * as path from 'path';
import { NestExpressApplication } from '@nestjs/platform-express';

async function bootstrap() {
  initializeApp({
    credential: cert(
      path.resolve(__dirname, '..', 'firebase-service-account.json'),
    ),
  });

  const app = await NestFactory.create<NestExpressApplication>(AppModule);
  app.set('trust proxy', 1);   // ← trusts X-Forwarded-For from Render's proxy
  app.useBodyParser('json', { limit: '64kb' });
  app.useBodyParser('urlencoded', { limit: '64kb', extended: true });

  const port = process.env.PORT ?? 3000;
  await app.listen(port, '0.0.0.0');
  console.log(`Listening on http://0.0.0.0:${port}`);
}
bootstrap();