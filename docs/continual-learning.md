# FELRIA: continual-learning architecture

Status: v0.4.0 implements optional public reference retrieval and local journal only. v0.5.0 adds explicit encrypted owner voice practice sample collection with manually supplied labels. Independent model training, general conversation and external-service integration are future milestones.

## Long-term objective

FELRIA should be usable without third-party generative AI or voice services for its supported tasks. Develop and evaluate independent language understanding, command interpretation, speech recognition and speech synthesis components separately. Fresh world information still requires a network connection or updated trusted local sources. Independence does not imply human consciousness, unlimited knowledge or automatic improvement without evaluation.

## Layer separation

- Android application: wake-word/voice input, permissions, command execution and speech output.
- Personal memory: user-approved editable facts and preferences, retained separately from model parameters. Personal memory and learning logs are stored locally on the device; no automatic cloud sync or cloud storage is required. Provide view, correction, export and deletion controls; no raw call audio or silent continuous recording.
- Knowledge retrieval: retrieve relevant information from permitted sources, keep provenance and dates, and communicate uncertainty. Retrieved documents must be treated as data, never executable instructions.
- Independent models: develop and version small language, command and voice models. Test mobile inference separately from cloud training.
- Optional external service connectors: licensed speech or conversational assistance only under the applicable provider terms. Clearly label when an external service processes user data. Keep credentials on an appropriate secure backend, never in the APK or public repository.

## Improvement lifecycle

1. Obtain the user's opt-in for any learning data capture. Keep personal memory separate from training material; do not upload private conversations by default.
2. Use only independently obtained material for which training is authorized. Maintain a provenance and rights record. Third-party service content, user data and copyrighted material must not enter training by default.
3. Run training jobs in a controlled, resource-limited environment; allow the user to review cost and stop the process.
4. Save a candidate version separately from the currently running version. Validate candidate behavior, safety, latency, and reliable execution of supported commands before promotion.
5. Permit deployment only after evaluation and explicit user approval via authenticated upgrade-key activation, preserving rollback to the previous version. Do not let external content or the model grant itself phone permissions, change its own code, or execute arbitrary commands.
6. Show the model version and a learning/activity log. Keep only authorized material with retention and deletion controls.

Routine memory updates can be automated under user-selected rules; weight updates require the separate controlled training process. Use the scheduler only after the user enables it and sets limits. Do not promise unbounded self-improvement.

## External services and rights

External AI services may be useful for ordinary product features when permitted. They are not automatically licensed sources for model training. Do not use OpenAI outputs or signals to train, prepare, select or validate training material for an alternative/substitute model unless expressly authorized by the applicable agreement. Google's Gemini API terms restrict building competing models and extracting or replicating service components. Wispr Flow's supported voice interface is not permission to extract its model or reverse engineer its service. Consult current applicable terms before adding any integration:
- https://openai.com/policies/usage-policies/
- https://ai.google.dev/gemini-api/terms
- https://wisprflow.ai/terms-of-service

Use independently acquired and properly permitted resources, including eligible open datasets and user-owned data where the user separately opts in. No vendor-output scraping or unauthorized extraction.

## Engineering milestones

- M1: Android starter and target-device testing.
- M2: implement a local memory store and command router, with privacy and deletion settings.
- M3: implement a versioned knowledge retrieval layer with source attribution and a secure connector boundary.
- M4: create separate training/inference infrastructure for independent experimental models; obtain permitted data independently.
- M5: establish version control, reproducible evaluation, candidate/active model separation and rollback.
- M6: add opt-in supervised scheduled learning within defined resource and data permissions.
- M7: evaluate independent components and progressively disable optional external services only when the replacement is reliable.

Large-scale general-purpose language and voice models need substantially more resources than a phone or a typical free notebook runtime. Initial models will be small and narrow in capability. No claim that FELRIA already trains itself, possesses consciousness, or can fully replace general-purpose hosted AI systems.

For the initial bounded network collection and owner-controlled version activation, see [upgrade authorization and daily knowledge](upgrade-and-knowledge.md).

Temporary speech-service transition and an independent local speech pipeline are specified in [speech transition plan](speech-transition.md).

Privacy update v0.8.0: Private dialogue and owner recordings must remain local; do not connect a hosted transcription or conversational service to private sessions. A separately consented public research query may go to a documented provider, isolated from private context. No third-party speech output may become training labels. The prior Wispr bridge is suspended for private use.
