# M6-01 — Battery benchmarking & optimization

**Epic:** M6 — Beta & polish

## Story
As a user, I want a 30-90 minute prayer session (including taraweeh) to cost only a small fraction of my watch's battery, so that using this app doesn't compete with the rest of my day's watch usage.

## Acceptance criteria
- [ ] Scripted 30-minute session benchmarked via batterystats on Pixel Watch 2 and Galaxy Watch 5+ (minimum device set per `PLAN.md` §3 device matrix)
- [ ] Exit target met: ≤5% battery per 30-minute session (per `PLAN.md` §4 M6 exit criterion)
- [ ] A 60-90 minute taraweeh-length session benchmarked and confirmed comfortably viable (per `PLAN.md` §3 "Battery budget")
- [ ] Any battery hotspots (wake lock misuse, sensor over-sampling, ambient redraw frequency) identified and fixed

## Technical notes
Reference: `PLAN.md` §4 M6 exit criterion, §3 "Battery budget", §5 testing strategy "Battery" row.

## Dependencies
Blocked by: m4-05-haptics-controller.md, m4-01-ambient-mode.md
