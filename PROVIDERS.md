# One workflow, three explicit live model choices
Author: Sandeep Belgavi

Start with `PRODUCT.md`: `propose` and `plan` use offline fixtures even when
credentials exist. Only `live` and `plan-live` select a real provider. Explicit
live mode defaults to Gemini. No provider is silently substituted on failure.
No paid inference was performed while preparing this edition.

Use a fresh lab directory/key. Set MODEL_ID to a model available to your account
or local Ollama server; no hard-coded name is promised universally available.
Provider model quality, tool support, region eligibility and billing need their
own evaluation. Tools still cannot approve or execute the simulated refund.

## Gemini (default live provider)
PowerShell:
```
$env:MODEL_PROVIDER = 'gemini'
$env:MODEL_ID = 'YOUR_AVAILABLE_GEMINI_MODEL'
# Set GOOGLE_API_KEY through your local secret mechanism; do not commit it.
mvn -q compile exec:java '-Dexec.mainClass=dev.belgavi.adk.product.ProductCli' '-Dexec.args=live-lab init'
mvn -q compile exec:java '-Dexec.mainClass=dev.belgavi.adk.product.ProductCli' '-Dexec.args=live-lab live proposal-1'
```
On POSIX shells use `export MODEL_PROVIDER=gemini` and `export MODEL_ID=...`.
GOOGLE_MODEL is retained as a compatibility fallback when MODEL_ID is absent.

## Ollama or Bedrock: build the pinned public reference first
```
python scripts/install_public_reference.py
mvn -Ppublic-reference test
```
This downloads public source/dependencies and installs a local SNAPSHOT; it does
not call models. Use Python3 on systems where that is the interpreter name.
Keep `-Ppublic-reference` on every subsequent Maven invocation for these providers.
See REFERENCE.md for the exact commit and Apache-2.0 attribution.

For Ollama, select an installed model with tool-calling support:
```
$env:MODEL_PROVIDER = 'ollama'
$env:MODEL_ID = 'YOUR_INSTALLED_TOOL_CAPABLE_MODEL'
$env:OLLAMA_API_BASE = 'http://127.0.0.1:11434'
```
The fork adapter appends `/api/chat`; supply the base URL, not that suffix.
This pack does not install a model or start Ollama. Local inference still needs
RAM/compute; tool behavior differs across models.

For Bedrock, the selected reference adapter uses bearer-token Converse requests:
```
$env:MODEL_PROVIDER = 'bedrock'
$env:MODEL_ID = 'YOUR_AVAILABLE_BEDROCK_MODEL_OR_PROFILE_ID'
$env:BEDROCK_REGION = 'YOUR_ENABLED_AWS_REGION'
# Set BEDROCK_API_KEY or AWS_BEARER_TOKEN_BEDROCK securely, outside files/history.
```
This adapter is not the AWS SDK default-credentials-chain variant. A role-only
profile does not satisfy its bearer-token requirement. Region/model access and
token validity must be checked separately. Remote endpoint overrides require
HTTPS. Do not send credentials to an untrusted endpoint.

Then initialize and propose with the same commands, adding `-Ppublic-reference`.
Specialists explicitly request maxOutputTokens=1024; optional Gemini thinking
profiles request4096. They do not promise identical output/usage semantics
across adapters. THINKING_BUDGET/THINKING_LEVEL are rejected for other providers.
The runner retains its12-call and90-second controls; this is not a currency cap
or proof that transport work stops instantly when a subscription is cancelled.

References: https://docs.ollama.com/api/chat ;
https://docs.aws.amazon.com/bedrock/latest/userguide/conversation-inference-call.html ;
https://ai.google.dev/gemini-api/docs/models
