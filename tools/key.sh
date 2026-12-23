# Opens the signing key: the SIGNING_KEY secret is the private half, 64 characters. tools/certificate.pem is the public half.
set -euo pipefail
# ignore anything that slipped in while copying: spaces, line breaks, invisible characters
S=$(printf %s "${SIGNING_KEY:-}" | tr 'A-F' 'a-f' | LC_ALL=C tr -cd '0-9a-f')
[ ${#S} -eq 64 ] || { echo "::error::SIGNING_KEY is ${#S} characters long instead of 64"; exit 1; }
cd "$(dirname "$0")"
printf %s "30310201010420${S}a00a06082a8648ce3d030107" | python3 -c "import sys;sys.stdout.buffer.write(bytes.fromhex(sys.stdin.read()))" | openssl ec -inform DER -out "$RUNNER_TEMP/key.pem" 2>/dev/null
[ "$(openssl pkey -in "$RUNNER_TEMP/key.pem" -pubout)" = "$(openssl x509 -in certificate.pem -noout -pubkey)" ] || { echo "::error::SIGNING_KEY doesn't match the certificate"; exit 1; }
P=$(openssl rand -hex 16)
echo "::add-mask::$P"
openssl pkcs12 -export -inkey "$RUNNER_TEMP/key.pem" -in certificate.pem -name hourtimer -out "$RUNNER_TEMP/key.p12" -passout "pass:$P"
rm "$RUNNER_TEMP/key.pem"
echo "KEYSTORE_FILE=$RUNNER_TEMP/key.p12" >> "$GITHUB_ENV"
echo "KEYSTORE_PASSWORD=$P" >> "$GITHUB_ENV"
