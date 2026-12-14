package avisaareia;

import java.nio.file.Files;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

/** Seed before mod initialization, after the test runner cleans its directory. */
public final class StandaloneFixture implements PreLaunchEntrypoint {
    @Override public void onPreLaunch() {
        try {
            var folder=FabricLoader.getInstance().getGameDir().resolve("avisa-areia");
            Files.createDirectories(folder);
            Files.writeString(folder.resolve("attention.json"),"{\"paused\":true,\"reason\":\"Historical contact lock\",\"message\":\"standalone regression\",\"mode\":\"saque\",\"at\":1}");
        } catch(java.io.IOException error) {throw new java.io.UncheckedIOException(error);}
    }
}
