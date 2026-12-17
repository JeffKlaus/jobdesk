import {env} from 'cloudflare:workers';
import {mcp} from '@/lib/mcp';
export const dynamic='force-dynamic';
export async function POST(r:Request){return mcp(r,env)}
