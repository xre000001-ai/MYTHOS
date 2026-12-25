package app.mythos.core.player;

import androidx.annotation.OptIn;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.HttpDataSource;
import java.io.IOException;
import java.util.Collections;

/**
 * Builds an HTTP response error for unit tests.
 *
 * <p>Kotlin refuses to pass null for the {@code DataSpec} and {@code responseBody} parameters, and a
 * real {@code DataSpec} cannot be built in a JVM unit test because it needs an
 * {@code android.net.Uri}. Java's platform types let the tests construct the exception without
 * touching either, and neither value is read by the code under test.
 */
@OptIn(markerClass = UnstableApi.class)
public final class HttpErrorTestSupport {

    private HttpErrorTestSupport() {}

    public static HttpDataSource.InvalidResponseCodeException rejected(int responseCode) {
        return new HttpDataSource.InvalidResponseCodeException(
                responseCode,
                "rejected " + responseCode,
                new IOException("http " + responseCode),
                Collections.emptyMap(),
                null,
                null);
    }
}
