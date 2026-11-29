# Licences and third-party notices

## VOID

Copyright © 2026 the VOID contributors. MIT licensed — see [../LICENSE](../LICENSE).

## Bundled filter sources

The four sources in `VOID/Filters/sources/` are written for this project and are
covered by the same MIT licence.

## Optional remote lists

These are **not** bundled. They are downloaded only when you ask for them, and
they keep their own licences:

| List | Licence | Homepage |
| --- | --- | --- |
| EasyList | CC BY-SA 3.0 | https://easylist.to/ |
| EasyPrivacy | CC BY-SA 3.0 | https://easylist.to/ |
| EasyList French | CC BY-SA 3.0 | https://easylist.to/ |
| Fanboy's Annoyances | CC BY-SA 3.0 | https://easylist.to/ |

CC BY-SA 3.0 is share-alike: if you redistribute a compiled pack that contains
these lists, that pack must carry the same licence and attribution. The bundled
pack contains none of them, which is why VOID can ship under MIT.

## Build-time dependencies

| Package | Licence | Used for |
| --- | --- | --- |
| esbuild | MIT | bundling the extension sources |
| jsdom | MIT | running engine tests against real DOM fixtures |

Neither is shipped inside the app or the extension: both are development-only
dependencies listed in `package.json`.

## Apple frameworks

WebKit, SwiftUI, Foundation and XCTest are used under the macOS SDK licence and
are not redistributed by this project.

## Trademarks

Safari, macOS, Mac, Xcode and Apple are trademarks of Apple Inc. VOID is not
affiliated with, endorsed by, or sponsored by Apple.
