# NOTICE

This project is a patch for [Baritone](https://github.com/cabaletta/baritone) and
ships Android binaries built from
[nether-pathfinder](https://github.com/babbaj/nether-pathfinder).

- Baritone: Copyright (c) leijurv, Brady and contributors. Licensed under
  LGPL-3.0. See `LICENSE`.
- nether-pathfinder: Copyright (c) babbaj. The upstream repository does not
  ship a license file; the binaries here are compiled unmodified from its
  public source tags (`v1.0` … `v1.6`) plus a three-line JNI probe used for
  self-testing (`native/probe/bap_probe.cpp`). If you redistribute this mod,
  keep this notice and follow the upstream project's terms.

The Android build influences only the platform the native library is compiled
for; no pathfinding code was changed.
