package pe.edu.uni.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import pe.edu.uni.backend.config.TriageIaProperties;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;

/**
 * Cifra con AES-256-GCM las claves del LLM que ingresa el administrador. La llave se deriva
 * (SHA-256) de APP_TRIAGE_IA_CLAVECIFRADO o, si falta, del secreto JWT. Sin ninguno de los dos se usa
 * una llave efímera: las claves guardadas dejan de poder leerse al reiniciar y hay que volver a ingresarlas.
 */
@Component
public class CifradoClaves {
    private static final Logger log = LoggerFactory.getLogger(CifradoClaves.class);
    private static final int IV = 12;
    private static final int TAG_BITS = 128;

    private final SecretKeySpec llave;
    private final SecureRandom aleatorio = new SecureRandom();

    @Autowired
    public CifradoClaves(TriageIaProperties propiedades, @Value("${app.jwt.secret:}") String secretoJwt) {
        this(elegir(propiedades.getClaveCifrado(), secretoJwt));
    }

    CifradoClaves(String secreto) {
        byte[] material;
        if (secreto == null || secreto.isBlank()) {
            material = new byte[32];
            aleatorio.nextBytes(material);
            log.warn("Sin APP_TRIAGE_IA_CLAVECIFRADO ni JWT_SECRET: las claves del LLM ingresadas por el administrador no sobrevivirán un reinicio");
        } else {
            material = sha256(secreto);
        }
        this.llave = new SecretKeySpec(material, "AES");
    }

    private static String elegir(String propia, String jwt) {
        return propia != null && !propia.isBlank() ? propia : jwt;
    }

    public String cifrar(String texto) {
        try {
            byte[] iv = new byte[IV];
            aleatorio.nextBytes(iv);
            var cifrador = Cipher.getInstance("AES/GCM/NoPadding");
            cifrador.init(Cipher.ENCRYPT_MODE, llave, new GCMParameterSpec(TAG_BITS, iv));
            byte[] cuerpo = cifrador.doFinal(texto.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(IV + cuerpo.length).put(iv).put(cuerpo).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo cifrar la clave", e);
        }
    }

    /** Vacío si el texto se cifró con otra llave o está dañado. */
    public Optional<String> descifrar(String cifrado) {
        try {
            byte[] datos = Base64.getDecoder().decode(cifrado);
            var cifrador = Cipher.getInstance("AES/GCM/NoPadding");
            cifrador.init(Cipher.DECRYPT_MODE, llave, new GCMParameterSpec(TAG_BITS, datos, 0, IV));
            return Optional.of(new String(cifrador.doFinal(datos, IV, datos.length - IV), StandardCharsets.UTF_8));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static byte[] sha256(String texto) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
