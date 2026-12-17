import { spawnSync } from 'node:child_process'
import { fileURLToPath } from 'node:url'

// Always target the local emulator. The SQL files are idempotent.
const executable = fileURLToPath(new URL('../node_modules/wrangler/bin/wrangler.js', import.meta.url))
for (const sql of ['drizzle/0000_records.sql', 'drizzle/0001_revisions.sql']) {
  const result = spawnSync(process.execPath,[executable,'d1','execute','DB','--local','--file',sql],{stdio:'inherit'})
  if (result.status !== 0) process.exit(result.status ?? 1)
}
