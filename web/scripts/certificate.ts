import { execFileSync } from 'node:child_process'
import { mkdirSync } from 'node:fs'
import {
  CERTIFICATE_DIR,
  CERTIFICATE_FILE,
  certificateNames,
  KEY_FILE,
  localHostName,
} from './phoneServer.ts'

/** Cria, com o mkcert, o certificado usado por "npm run dev:celular". */
const name = localHostName()
mkdirSync(CERTIFICATE_DIR, { recursive: true })

try {
  const names = certificateNames(name)
  execFileSync('mkcert', ['-cert-file', CERTIFICATE_FILE, '-key-file', KEY_FILE, ...names], {
    stdio: 'inherit',
  })
  const authority = execFileSync('mkcert', ['-CAROOT'], { encoding: 'utf8' }).trim()
  console.log(`
Certificado criado para: ${names.join(', ')}

No iPhone, uma vez só: instale ${authority}/rootCA.pem e libere a confiança nele.
Nunca envie o rootCA-key.pem: com ele, qualquer pessoa cria certificados em que o seu iPhone confia.

Depois, rode "npm run dev:celular" e abra https://${name}.local:5173 no Safari.`)
} catch (error) {
  const missing = error instanceof Error && 'code' in error && error.code === 'ENOENT'
  console.error(
    missing
      ? 'O mkcert não está instalado. Rode "brew install mkcert" e "mkcert -install".'
      : 'O mkcert não conseguiu criar o certificado.',
  )
  process.exitCode = 1
}
