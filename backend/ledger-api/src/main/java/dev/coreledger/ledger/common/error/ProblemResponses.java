package dev.coreledger.ledger.common.error;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.MediaType;
import tools.jackson.databind.json.JsonMapper;

/**
 * The API's error format (RFC 9457 problem JSON), in one place. Controllers get it through
 * {@link ApiExceptionHandler}; filters that answer before a controller runs write it with {@link #write}.
 */
public final class ProblemResponses {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private ProblemResponses() {}

    /** The documentation address for an error code, e.g. ".../problems/rate-limited". */
    static URI type(ErrorCode code) {
        return URI.create(
                "https://coreledger.dev/problems/" + code.name().toLowerCase().replace('_', '-'));
    }

    /** Writes an error response straight to the servlet response, with optional extra fields. */
    public static void write(HttpServletResponse response, ErrorCode code, String detail, Map<String, Object> extra)
            throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", type(code).toString());
        body.put("title", code.title());
        body.put("status", code.status().value());
        body.put("detail", detail);
        body.put("code", code.name());
        body.putAll(extra);
        response.setStatus(code.status().value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        JSON.writeValue(response.getWriter(), body);
    }
}
