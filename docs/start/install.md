# Install it

You need **Minecraft 1.21.1** and **NeoForge** for that version.

=== "I have the .jar"

    <div class="steps" markdown>

    ### Install NeoForge 1.21.1
    Download the installer from [neoforged.net](https://neoforged.net/), run it and choose **Install client**.

    ### Open the mods folder
    Press ++win+r++, type `%appdata%\.minecraft\mods` and press ++enter++. Create the folder if it is missing.

    ### Copy the mod
    Put the Prism Engine `.jar` there. Nothing else: the animation library it uses is inside it.

    ### Start the game
    Choose the **NeoForge** profile in the launcher and open a world with **cheats allowed**.

    </div>

=== "I have the source code"

    <div class="steps" markdown>

    ### Install JDK 21
    Get it from [Adoptium](https://adoptium.net/) and pick version **21**.

    ### Download the code
    On the [repository page](https://github.com/FuriusMaximus55/Prism-Engine) press **Code → Download ZIP** and unzip it.

    ### Run or build
    Open a terminal in that folder (right click → *Open in Terminal*).

    ```powershell
    .\gradlew.bat runClient   # starts Minecraft with the mod
    .\gradlew.bat build       # creates the .jar in build\libs
    ```

    The first time takes several minutes.

    </div>

!!! success "Did it work?"
    Create a world with cheats and type `/prism play prismengine:nova`. If you see it, you are done.
