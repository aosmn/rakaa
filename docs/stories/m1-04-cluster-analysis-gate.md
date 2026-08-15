# M1-04 — Offline separability analysis (go/no-go)

**Epic:** M1 — Sensor spike & trace recorder ⚠️ go/no-go gate

## Story
As a product owner, I want offline proof that sujood is separable from ruku/qiyam/jalsa in the recorded gravity-vector data, so that we don't build the full detection core (M2) on top of a sensing approach that doesn't work.

## Acceptance criteria
- [ ] Offline script/notebook computes gravity vectors + stillness variance for all M1-03 traces
- [ ] Visualized or quantified: sujood windows form a cluster separable from ruku/qiyam/jalsa windows with a margin a simple nearest-centroid matcher could exploit
- [ ] Written finding: **go** (proceed to M2 as planned) or **no-go** (gyro/barometer fusion or other approach required) — decision recorded, not just implied
- [ ] If no-go: this story is not "done" until a revised technical approach is proposed and PLAN.md is updated accordingly

## Technical notes
Reference: `PLAN.md` §4 M1 exit criterion — explicit stop-and-rethink gate. Do not proceed to M2 stories until this one is closed with a "go" decision.

## Dependencies
Blocked by: m1-03-collect-labeled-traces.md
