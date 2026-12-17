declare namespace Cloudflare {
 interface Env { DB: D1Database; BUCKET: R2Bucket; DESK_OWNER?: string; }
}
interface ImportMetaEnv { readonly DEV:boolean; readonly VITE_DESK_ORIGIN?: string }
interface ImportMeta { readonly env: ImportMetaEnv }

declare module '*?worker' { const worker: { new (): Worker };export default worker }
