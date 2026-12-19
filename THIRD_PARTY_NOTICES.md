# Third-party code included in this repository

Most dependencies are pulled in by Gradle and are credited in the app's
About screen. The following are copied into the source tree because they
are no longer maintained or are only published on JitPack.

| Code | Upstream | Version | License | Location |
| --- | --- | --- | --- | --- |
| TouchImageView | https://github.com/MikeOrtiz/TouchImageView | 3.0.3 | MIT | `app/src/main/java/com/cosmos/unreddit/thirdparty/touchview/` |
| FullDraggableHelper | https://github.com/PureWriter/FullDraggableDrawer | 1.0.3 | Apache-2.0 | `app/src/main/java/com/cosmos/unreddit/thirdparty/drawer/` |

## Data

| Data | Source | Version | License | Location |
| --- | --- | --- | --- | --- |
| Privacy enhancer instance lists | https://github.com/libredirect/instances (`data.json`) | commit `2154a974b9ef`, 2026-12-19 | GPL-3.0 | `app/src/main/res/raw/instances.json` |

The instance hosts are taken as published, keeping only plain HTTPS hosts; the service
patterns are this project's own. Refresh with `scripts/update-privacy-instances.py`.

## Notes on the code

The only changes are to the package names (and, for TouchImageView, the
`R` import). The full license text is kept at the top of each file.
