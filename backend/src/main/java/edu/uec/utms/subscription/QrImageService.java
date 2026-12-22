package edu.uec.utms.subscription;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.util.Base64;

/** Renders boarding tokens as PNG (raw bytes for email, data URL for the app). */
@Service
public class QrImageService {

    public byte[] toPngBytes(String payload) {
        try {
            var matrix = new QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 320, 320);
            var out = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("QR image generation failed", e);
        }
    }

    public String toDataUrl(String payload) {
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(toPngBytes(payload));
    }
}
