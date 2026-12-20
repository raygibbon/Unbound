# U03: Reusable UI

Status: IN PROGRESS

Initial activity-local button styles and bitmap cache added.

Remaining: Extract central theme and reusable widgets; implement full control states and dialogs.

Continuation: supplied transparent metal frame segments are drawn by `MetalFrameDrawable`, with manifest slice margins. Panels, cards and buttons use the frame; selected and primary controls use the supplied red and green textures. Dialogues and the full component/state matrix are still incomplete.
