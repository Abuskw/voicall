import { HttpException, Injectable, Logger } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';

@Injectable()
export class TermiiService {
  private readonly log = new Logger(TermiiService.name);

  constructor(private cfg: ConfigService) {}

  private get base() {
    return this.cfg.get<string>('TERMII_BASE_URL') ?? 'https://api.ng.termii.com';
  }

  async sendOtp(phone: string) {
      if (process.env.DEV_OTP_BYPASS === 'true') {
    this.log.warn(`[DEV] OTP for ${phone} is 123456`);
    return { pinId: `dev-${phone}`, smsStatus: 'DEV_MODE' };
  }
    const res = await fetch(`${this.base}/api/sms/otp/send`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        api_key: this.cfg.get('TERMII_API_KEY'),
        message_type: 'NUMERIC',
        to: phone,
        from: this.cfg.get('TERMII_SENDER_ID') ?? 'Voicely',
       channel: 'dnd',
        pin_attempts: 3,
        pin_time_to_live: 5,
        pin_length: 6,
        pin_placeholder: '< 1234 >',
        message_text: 'Your Voicall code is < 1234 >. Valid for 5 minutes.',
        pin_type: 'NUMERIC',
      }),
    });

    const body = await res.json().catch(() => ({}));
    if (!res.ok) {
      this.log.error(`Termii send failed ${res.status}: ${JSON.stringify(body)}`);
      throw new HttpException('OTP send failed', 502);
    }
    return body as { pinId: string; smsStatus: string };
  }

  async verifyOtp(pinId: string, pin: string) {
    const res = await fetch(`${this.base}/api/sms/otp/verify`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        api_key: this.cfg.get('TERMII_API_KEY'),
        pin_id: pinId,
        pin,
      }),
    });

    const body = await res.json().catch(() => ({}));
    if (!res.ok) {
      this.log.error(`Termii verify failed ${res.status}: ${JSON.stringify(body)}`);
      throw new HttpException('OTP verify failed', 502);
    }
    return body as { verified: string; msisdn: string };
  }
}