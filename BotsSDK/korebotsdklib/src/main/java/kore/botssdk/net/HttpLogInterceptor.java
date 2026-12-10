package kore.botssdk.net;

import androidx.annotation.NonNull;

import java.io.IOException;

import kore.botssdk.utils.LogUtils;
import okhttp3.Interceptor;
import okhttp3.Response;
import okhttp3.logging.HttpLoggingInterceptor;

/**
 * Logs HTTP traffic only when SDK logs are enabled through {@link LogUtils#enableLog(boolean)}.
 * The flag is read on every request, so it can be switched at any time.
 * Sensitive headers are always redacted.
 */
public final class HttpLogInterceptor implements Interceptor {
    private static final String LOG_TAG = "KoreHttp";

    private final HttpLoggingInterceptor delegate;

    public HttpLogInterceptor() {
        delegate = new HttpLoggingInterceptor(message -> LogUtils.d(LOG_TAG, message));
        delegate.setLevel(HttpLoggingInterceptor.Level.BODY);
        delegate.redactHeader("Authorization");
        delegate.redactHeader("Cookie");
        delegate.redactHeader("Set-Cookie");
    }

    @NonNull
    @Override
    public Response intercept(@NonNull Chain chain) throws IOException {
        if (!LogUtils.isEnabled()) {
            return chain.proceed(chain.request());
        }
        return delegate.intercept(chain);
    }
}
