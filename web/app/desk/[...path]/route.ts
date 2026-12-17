import {env} from 'cloudflare:workers';
import {router} from '@/lib/server';
export const dynamic='force-dynamic';
export async function GET(r:Request){return router(r,env)}
export async function POST(r:Request){return router(r,env)}
