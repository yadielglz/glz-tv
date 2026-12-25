# GLZ TV for Samsung TVs

Web TV (tv.glztech.com) as an app on the TV, made for the remote. For Samsung TVs from 2022 (Tizen 6.5) on.
You sign in with a viewer from GLZ Hub (Web viewers), not with a pairing code.

The player itself comes from the website, so it updates on its own. Install again only when this folder changes.

## Install

You need a computer (the first time), on the same network as the TV, and a free Samsung account.

1. **On the TV:** open Apps, press 1 2 3 4 5 on the remote (or on its on-screen numbers), turn on Developer mode,
   type the computer's IP address and restart the TV (hold the power button until it comes back).
2. **On the computer:** get [Apps2Samsung](https://github.com/Apps2Samsung/Apps2Samsung), pick the TV, choose a custom
   `.wgt` file and select `GLZ-TV-Samsung-<version>.wgt`.
3. It asks you to sign in to Samsung once. That makes the certificate the TV wants; Samsung ties it to this TV.

Apps2Samsung is made by others, not by Samsung or us. Samsung's own way is Tizen Studio with a Samsung certificate.

## Remote

| Key | Does |
|---|---|
| Arrows, OK | Move and choose |
| Back | One step back; twice on Home leaves the app |
| Channel up and down | Next and previous channel |
| Channel list, Guide | The channel list while watching, otherwise the guide |
| Play/Pause | Pause and play |

## Build

`bash samsung/build.sh` writes `samsung/dist/GLZ-TV-Samsung.wgt`.
