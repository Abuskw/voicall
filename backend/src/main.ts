import { NestFactory } from '@nestjs/core';
import { AppModule } from './app.module';
import { initializeApp, cert } from 'firebase-admin/app';
import * as fs from 'fs';
import * as path from 'path';
import { NestExpressApplication } from '@nestjs/platform-express';

async function bootstrap() {
  // Firebase service account — supports both base64 env var (Render) and local file (dev)
  const b64 = process.env.FIREBASE_SERVICE_ACCOUNT_B64;
  if (b64) {
    const json = Buffer.from(b64, 'base64').toString('utf-8');
    initializeApp({ credential: cert(JSON.parse(json)) });
    console.log('Firebase Admin initialized from FIREBASE_SERVICE_ACCOUNT_B64');
  } else {
    const filePath = path.resolve(__dirname, '..', 'firebase-service-account.json');
    initializeApp({ credential: cert(filePath) });
    console.log('Firebase Admin initialized from local file');
  }

  const app = await NestFactory.create<NestExpressApplication>(AppModule);
  app.set('trust proxy', 1);   // Render sits behind a proxy — trust X-Forwarded-For

  const port = process.env.PORT ?? 3000;
  await app.listen(port, '0.0.0.0');
  console.log(`Listening on http://0.0.0.0:${port}`);
}
bootstrap();
