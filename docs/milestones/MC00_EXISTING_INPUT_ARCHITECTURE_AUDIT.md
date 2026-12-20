# MC00: Existing input architecture audit

Status: OPEN.

## Scope

Existing input architecture audit. Preserve original game presentation and existing layouts.

## Acceptance

Implement and verify the scoped behavior; record exact evidence and unresolved defects.

## Evidence

NOT RUN unless recorded below or in the implementation ledger.

## Audit, 2026-12-01

RiftDeck currently uses SDL2, not SDL3. SDLActivity forwards Android touch into SDL2; SDL touch-to-mouse and mouse-to-touch synthesis are disabled by existing hints, and synthetic touch mouse events are filtered again. The SDL adapter dispatches normalized fingers into rift_touch.cpp; the C overlay core supplies geometry and ownership. UZDoom queues posted key and GUI events; its menu implements its own key-repeat timing. Touch and Android controller key edges share an ownership table. Lifecycle events clear touch state. A menu click uses UZDoom GUI mouse events and original menu coordinates. The user reports a skull cursor moving or selecting repeatedly; the source has not yet been identified by a trace.
