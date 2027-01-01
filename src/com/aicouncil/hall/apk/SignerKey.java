package com.aicouncil.hall.apk;

import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;

/** 内置的产出应用签名密钥（用于议员们生成的原生 APK，确保同包名可覆盖升级）。 */
public final class SignerKey {
    private SignerKey() { }

    private static final String PRIV = "MIIEvQIBADANBgkqhkiG9w0BAQEFAASCBKcwggSjAgEAAoIBAQCPLnFFjinX60T41WGP+TapoEHTCK5ySS6Z4mBGxQ44wjvPNkVNCuIxIzTX2WNMHfyCVOQGAbQMvYtv8S/7uavIbD+OJQhfQS9uJS886pxdoi99ZyTpFMHF/TcARrys85BIRWPancoupPnZKhKbbZhoYAoF9o9OXJGt4epMLR1/4CkHjOpCcmwrOg6jxFhGwfCUTWTtnc74Uue77ETWgDPKyIUwKIHy40mTfPpGhWmyeKvMmgSMMFW3yp42pe+em92PFlzgc/XFw5hL9KDpM+09/GorSINPEV3NyvhgwB2dkiZe5OWhhVaXyVYRUSEINXN9/q3mN9gulmSbOTyAtlQvAgMBAAECggEADZoSB6iy3+telixLLuQJZdbZZKS2pxkS/2pqeVP0qb6wnjA1KCr9ruuodE2XVHP6zh97Y/iwc+S5Gi11lfp0T79neueYt9fXm3qWgLkhmUw0KmZsiA9BPepJWdIzz/2kD2w2yV4OXB0EYTV70V55c9zqcYOT5z6oVjZCeEccPiQBx1QcJ1K39JlHSe2NAv03q4TEnF8vSlbBBFH3jDdEy3zynVQxMt9wCYsT6Mbq0mcW4zzjCICoEsuQ7gpVwY2wmPIAmqGZwfsFSDd4uquQUfLO3qAjxpq5Rfr8/NYxooazQJgh+HFrp4VSwZdP4LI1TH6DuYm+BMyLQj04CJMxSQKBgQDIrmxrp/5oAE59pndAij3XM0oSbvVZ2TZXcSUtEj9Rqoc6lf9AfFyW6SnxkwRBLLadYDdgQy/bUTeLQqBn2T/3+DZcl/qr2f73seTFz8M5wUQpmhnFyF+Vc4nynyqBNX4UXG73mjlCvRHUQvqkyYmWQlrqygNmPp17neJ3WOnQ2QKBgQC2pmTjzokgU/YFpjX6vvCAuMp2iyOi8NnTm5IBvWhnsoTfhFd+LesJ7y/klYkxZ51Wvr4CvXMtKuCwynsEBD0ufN63sFo92ybCv4uQh/aAsqfd7qcLfA0wNfLpUp/Lwn38/9j0k7dW3DRzDf58MIzf17Gmv+ajhLJ2zCCVq+eoRwKBgQCzN0mt7s381OFDxwjSg2Jsr+ojgiHsRlYISwwXLyeK6A5yHIhib21EfB+wFEoFZkgDTWzGs9mmM+a1oB+d/l7pNSpfEH6VQE45qA2VNlCzYExeFreTcLkjv5XfLZOI5ludFVsoFfuzBSRJ+jLaPP15SfLloNjeU2bSgZJAYRAWKQKBgD1BQpav3ocsAVdVrcbBIHFbB/OHqFTuB2+TPf09Y3VbhnpbrOgRSEEVqW80w0UBZeAAqkLK/ISKW76OuYDYVxhvIlZiW3FhPPeVO54mKwJwaCHi9rzARsADZ8rePd8dBBnESCOGIreLtD9d0xodQjGT6e1tcFEooJ18yfTIKTHjAoGABjOMAKm+VVi8EUCPRf2PoGV/JQUaI1JcfdmVUk+dzKeKYGvmP+8UGAa3lnQ+kZS+I90Bi2avxh7nN8Wu8HHEokFBDDrWbQDzjUaugThdqfPxQxlG8DF827RfH/uyGZFjwkIx8zzKHJjCt9hg0pZvgcFF4P612B17+rvDGkdh+EY=";
    private static final String CERT = "MIIDMTCCAhmgAwIBAgIIUVwSDryt8d4wDQYJKoZIhvcNAQELBQAwRjESMBAGA1UEChMJQUlDb3VuY2lsMQ0wCwYDVQQLEwRBcHBzMSEwHwYDVQQDExhBSSBDb3VuY2lsIEdlbmVyYXRlZCBBcHAwIBcNMjcwMTAxMDY1ODI2WhgPMjA1NjEyMjQwNjU4MjZaMEYxEjAQBgNVBAoTCUFJQ291bmNpbDENMAsGA1UECxMEQXBwczEhMB8GA1UEAxMYQUkgQ291bmNpbCBHZW5lcmF0ZWQgQXBwMIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAjy5xRY4p1+tE+NVhj/k2qaBB0wiuckkumeJgRsUOOMI7zzZFTQriMSM019ljTB38glTkBgG0DL2Lb/Ev+7mryGw/jiUIX0EvbiUvPOqcXaIvfWck6RTBxf03AEa8rPOQSEVj2p3KLqT52SoSm22YaGAKBfaPTlyRreHqTC0df+ApB4zqQnJsKzoOo8RYRsHwlE1k7Z3O+FLnu+xE1oAzysiFMCiB8uNJk3z6RoVpsnirzJoEjDBVt8qeNqXvnpvdjxZc4HP1xcOYS/Sg6TPtPfxqK0iDTxFdzcr4YMAdnZImXuTloYVWl8lWEVEhCDVzff6t5jfYLpZkmzk8gLZULwIDAQABoyEwHzAdBgNVHQ4EFgQUdgCWuYEUWaOeEhVVyoNNJMM8ndkwDQYJKoZIhvcNAQELBQADggEBAEt7rX/N85dghDk1aRzPfrLXsg/FRJ7WhoH39NAqFu27vQEeUOoPRJoE8Gjb+jedZsQ31/+PURuf7kCmRtmgCaXpPLZaXxD66rrb5NySFoYnjh3jFkmAGyKxrkbwZc4vthuTHFWGSCqIYYeuT9aDuAgcnfp/1mf3HUz9HTwyWp5zcrK8di6J3WSmAoVbCnG5oYOnFedGptFeE62NU+irBnQPXdOZIMGRflmWfHAroSYaGxoOuELjfTPtsLRtloDn+L2nyHBRnz5SaL0wc9FKD617CxVyeISiRyvvf1dAgCCPgPXNKNGRurWLV8f91VhOh+V5ysB/wnYSpJttQvWaIAU=";

    public static byte[] certDer() {
        return decodeB64(CERT);
    }

    public static PrivateKey privateKey() {
        try {
            byte[] der = decodeB64(PRIV);
            return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (Exception e) {
            throw new RuntimeException("加载签名密钥失败：" + e.getMessage());
        }
    }

    private static byte[] decodeB64(String s) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream(s.length() * 3 / 4 + 3);
        int buf = 0, bits = 0;
        String tbl = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '=') break;
            int v = tbl.indexOf(c);
            if (v < 0) continue;
            buf = (buf << 6) | v;
            bits += 6;
            if (bits >= 8) {
                bits -= 8;
                out.write((buf >> bits) & 0xFF);
            }
        }
        return out.toByteArray();
    }
}
