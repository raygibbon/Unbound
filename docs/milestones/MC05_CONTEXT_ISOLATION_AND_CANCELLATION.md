# MC05: Context isolation and cancellation

Status: OPEN.

## Scope

Context isolation and cancellation. Preserve original game presentation and existing layouts.

## Acceptance

Implement and verify the scoped behavior; record exact evidence and unresolved defects.

## Evidence

NOT RUN unless recorded below or in the implementation ledger.

## Current evidence

Existing context transitions release held keys; cancelled direct menu touches release outside item coordinates. Atomic handling of queued events and text/dialogue contexts still require verification.
