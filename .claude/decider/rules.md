# Decider rules

- **Posture**: solo. Smallest shippable slice, iterate. Ships through the `store-release` skill to three stores: Play internal testing, App Store review with automatic release, Galaxy Store review. Promoting the Play build to production is the owner's step.
- **Users**: consumers browsing NASA Mars rover photos and educational facts; no accounts, no user-generated data.
- **Collaborators**: none. NASA's public API and the Firestore facts collection are the only external contracts.
- **Stack constraints**: Compose Multiplatform, Android, iOS and desktop from `shared/src/commonMain`; ViewModel + state per `docs/ARCHITECTURE.md`.
- **Non-negotiables**: `App*` component family and tokens per `docs/DESIGN_SYSTEM.md`. `docs/ARCHITECTURE.md` is strong precedent, not law: when an option contradicts it, escalate and offer to update the doc.
- **Tie-breaker override**: position 2 is "fastest to ship", position 3 is "easiest to undo".
- **Copy**: English only. Inline copy in a composable is acceptable; `strings.xml` is for copy shared across several call sites (`AGENTS.md` § Strings & Localization). No translation, so `needs-translation` is never flagged.
