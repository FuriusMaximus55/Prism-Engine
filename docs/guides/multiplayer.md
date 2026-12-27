# Play with friends

1. Install the mod on the **server** and on every **player**.
2. Put your effects in the server's `prisms/` folder.

That is all. The server sends effects, shaders, images and models to the players who join, and sends changes every few seconds.

| Limit | Value |
|---|---|
| One file | 2 MB |
| All together | 16 MB, 512 files |

!!! info "For players"
    A server shader runs code on your graphics card. If you do not want that, set `acceptServerFiles = false` in the configuration.

Client and server must use the same mod version.
