# Local mods

> Supported for **Arma 3** and **DayZ** only.

Local mods are mod folders you manage yourself — they are not downloaded from Steam Workshop.

1. **Place the mod folder** in the correct subdirectory of your mods storage path:
   - Arma 3: `<mods dir>/local/ARMA3/<ModName>`
   - DayZ: `<mods dir>/local/DAYZ/<ModName>`

   With Docker the mods dir lives inside your `STORAGE_PATH` volume (e.g. `$STORAGE_PATH/mods/local/ARMA3/<ModName>`).
   Without Docker it is the value of `directory.mods` in `application.properties` (default `/home/armaservermanager/mods`).

2. **Sync** — in the UI, open the **Mods** page and switch to the **Local Mods** tab, then click **Sync local mods**.
   Sync scans the directories, registers new mod folders, refreshes existing ones, removes entries for deleted
   folders, lowercases all file names (required by the game), copies `.bikey` files into each installed server's
   `keys` directory, and creates the necessary symlinks.

3. **Enable on a server** — edit your server and add the local mod to the active mod list, just like a workshop mod.
