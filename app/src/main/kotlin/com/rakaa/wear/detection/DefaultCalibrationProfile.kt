package com.rakaa.wear.detection

/**
 * The single hardcoded [CalibrationProfile] `SessionService` (m3-01) uses until
 * the onboarding calibration wizard (m5-01) exists — explicitly sanctioned as an
 * interim state by `PLAN.md` §4 M3's own milestone description ("Hardcoded
 * calibration from M1 data") and m3-03's AC ("Uses hardcoded/placeholder
 * calibration data from M1 traces"). Not a shortcut invented for this story.
 *
 * These are the *same* real, verified values `core-detection`'s golden-trace
 * tests are calibrated against (`buildGoldenCalibrationProfile()` in
 * `PipelineTestSupport.kt`, derived from the Dhuhr trace, plus a Maghrib trace
 * for `leanCentroid` — see m2-03's story notes for the cross-trace similarity
 * numbers that justify them), copied here rather than re-derived, since
 * `core-detection`'s test resources aren't shipped in the app and can't be
 * read at runtime. `core-detection` itself must not embed a default profile
 * (m2-03's AC: "no hardcoded per-user data") — this is `app`-module,
 * session-vertical-slice-only scaffolding.
 *
 * Inherits the same known limitation already on record: calibrated from a
 * single person, one wrist, one strap fit. Not expected to generalize until
 * replaced by a real per-user calibration (m5-01) built on `m1-03`'s eventual
 * diverse dataset.
 */
@Suppress("MagicNumber") // Real, verified calibration data copied from a committed trace, not arbitrary literals.
val defaultCalibrationProfile =
    CalibrationProfile(
        sujoodCentroid = Orientation(0.8266041810843291, -0.43680072171986495, 0.34111427342948225),
        rukuCentroid = Orientation(0.7487660303828018, 0.14951545938732097, -0.645655169832007),
        jalsaCentroid = Orientation(0.5076839657006471, -0.5091363162997036, 0.6888636310232101),
        leanCentroid = Orientation(0.9294617038555574, -0.33988604015477164, -0.10044835659887368),
        stillnessVarianceThreshold = 0.01,
    )
