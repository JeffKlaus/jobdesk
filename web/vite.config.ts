import {defineConfig} from "vite";
import {cloudflare} from "@cloudflare/vite-plugin";
import vinext from "vinext";
export default defineConfig({
 server:{host:"127.0.0.1",strictPort:true,fs:{deny:[".env",".env.*","**/.git/**","**/.wrangler/**","**/.dev.vars*"]}},
 plugins:[vinext(),cloudflare({viteEnvironment:{name:"rsc",childEnvironments:["ssr"]},inspectorPort:false})]
});
