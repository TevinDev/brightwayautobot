package za.co.brightway.platform.branding.service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import org.apache.batik.transcoder.TranscoderInput;
import org.apache.batik.transcoder.TranscoderOutput;
import org.apache.batik.transcoder.image.PNGTranscoder;
import org.springframework.stereotype.Component;

/** SVG → PNG via Batik (pure Java, no native deps). Renders at 1024px width. */
@Component
public class PngTranscoder {

    public byte[] toPng(String svg, int widthPx) {
        try {
            PNGTranscoder transcoder = new PNGTranscoder();
            transcoder.addTranscodingHint(PNGTranscoder.KEY_WIDTH, (float) widthPx);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            transcoder.transcode(new TranscoderInput(new ByteArrayInputStream(svg.getBytes(java.nio.charset.StandardCharsets.UTF_8))),
                    new TranscoderOutput(out));
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("We couldn't prepare your logo download. Please try again.", e);
        }
    }
}
