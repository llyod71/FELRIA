# FELRIA 0.18.0 — owner-operated AI gateway

The Worker is optional. Private chat and local voice still run without it.
This kit is not a deployed service. Never send API keys in chat, commit them
to GitHub, embed them in the APK, or use an untrusted public gateway.

## Set up on Android
1. Back up and update FELRIA to 0.18.0. Sign in to your own Cloudflare account
   at https://dash.cloudflare.com/ in your browser. Open Workers & Pages,
   create a Worker (choose its Hello World starter), deploy it, and note the
   exact HTTPS workers.dev URL. Open the code editor and replace the starter
   with the full content of worker.mjs, then deploy. The extension is
   irrelevant in the dashboard's JS module editor.
2. Generate a 64-character lowercase hexadecimal token from 32 random bytes
   using a trusted password manager or FELRIA: Home > Intelligence Core >
   Manage > Configure gateway > Generate connection token. Enter the Worker
   origin, copy the generated token privately, and SAVE before leaving FELRIA.
   Store the token securely, then clear it from your clipboard after setup.
   This gateway token is NOT your short manual-upgrade word.
3. In your Worker's Settings > Variables and Secrets, add a secret named
   FELRIA_GATEWAY_TOKEN, with exactly that token. Do not use a plain-text
   variable. Save/deploy. Disable Worker observability/logging where possible,
   do not add request-body logging, and never share this token.
4. Choose the providers to enable; one is sufficient. Create keys inside your
   own provider accounts, configure API access and billing limits if available,
   and add as Worker Secrets:
   OPENAI_API_KEY    https://platform.openai.com/api-keys
   GEMINI_API_KEY    https://aistudio.google.com/apikey
   ANTHROPIC_API_KEY https://console.anthropic.com/
   The deployed worker uses gpt-6-luna, gemini-helium, claude-haiku-5-5.
   Access to particular models depends on your account and region. Provider API
   use may cost money; a consumer ChatGPT/Gemini/Claude subscription is not API
   access. Monitor provider usage and configure quotas/budget alerts. The
   gateway is stateless: it does not implement its own global rate limit.
   Configure a Cloudflare rate-limiting rule if available. Rotate a leaked
   gateway secret or provider key immediately and update FELRIA.
5. In FELRIA > Home > Intelligence Core > Manage > Check gateway connection.
   This sends only the token and checks which secret names are configured.
   It cannot confirm key validity, model access, or available balance.
6. Tap Ask online AI, choose a configured provider, enter a PUBLIC question
   of up to 180 characters, and review the exact model, destination, and
   cost disclosure. Approve & send only when ready. Try: Explain photosynthesis.
   An actual answer should appear inside FELRIA with the provider/model label.
   Do not paste private information, even when the filter does not detect it.
7. Removing a gateway from the phone deletes the local encrypted token.
   It does not revoke Worker secrets. Revoke/rotate them in Cloudflare.
   Network Lockdown prevents requests; a request already transmitted can
   still be processed or billed even if cancelled.

## What this does and does not do
- Android stores the revocable gateway token encrypted via Android Keystore
  AES-GCM. Provider keys are stored as Worker secrets, never in Android.
- The Worker forwards only the selected standalone public question plus a
  generic FELRIA instruction. No private chat history, memory, microphone
  recordings, device credentials, or local action permissions are forwarded.
- The Worker code itself does not persist or log questions. The hosting
  service and individual providers still process requests and may maintain
  logs or retain data under their terms. OpenAI/Gemini requests set store:false;
  this is not a guarantee of zero retention or no training.
- No model calls itself automatically, executes returned instructions, or
  trains FELRIA's weights. No online model uses a live web tool in this
  release: existing Web Search / Wikipedia / Brave remain the way to look up
  live/public information. No automatic retry or failover after a send.
- The HTML preview is a local simulation; never enter real secrets there.
- Test adapters with Node 18+: node worker.test.mjs. Tests mock API responses
  and do not make calls or consume credits. Live accounts must be tested by
  their owner after deployment.
