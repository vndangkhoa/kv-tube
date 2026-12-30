import { NextRequest, NextResponse } from 'next/server';
import {
  getAuthStatus,
  startDeviceLogin,
  pollDeviceLogin,
  signOut,
} from '../../../services/innertubeEngine';

export const dynamic = 'force-dynamic';

const NO_STORE = { 'Cache-Control': 'no-store, no-cache, must-revalidate' };

export async function GET() {
  return NextResponse.json(getAuthStatus(), { headers: NO_STORE });
}

export async function POST(req: NextRequest) {
  try {
    const body = await req.json().catch(() => ({}));
    const action = String(body?.action || '').trim().toLowerCase();

    if (action === 'start') {
      const data = await startDeviceLogin({
        clientId: body.clientId,
        clientSecret: body.clientSecret,
      });
      return NextResponse.json(data, { headers: NO_STORE });
    }

    if (action === 'poll') {
      const data = await pollDeviceLogin({
        deviceCode: body.deviceCode,
        clientId: body.clientId,
        clientSecret: body.clientSecret,
      });
      return NextResponse.json(data, { headers: NO_STORE });
    }

    if (action === 'signout') {
      const data = await signOut();
      return NextResponse.json(data, { headers: NO_STORE });
    }

    return NextResponse.json({ error: 'Invalid action' }, { status: 400, headers: NO_STORE });
  } catch (err: any) {
    return NextResponse.json(
      { error: err?.message || 'YouTube auth request failed' },
      { status: 500, headers: NO_STORE }
    );
  }
}
