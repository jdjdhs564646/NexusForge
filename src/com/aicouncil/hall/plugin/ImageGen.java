package com.aicouncil.hall.plugin;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/** 文生图：零密钥、零第三方 SDK，直连公开生图接口拉取图片字节。 */
public class ImageGen {
    private static final String UA = "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36";

    public static byte[] generate(String prompt, int width, int height, long seed) throws Exception {
        if (prompt == null || prompt.trim().isEmpty()) throw new IOException("画面描述为空");
        String q = URLEncoder.encode(prompt.trim(), "UTF-8").replace("+", "%20");
        String url = "https://image.pollinations.ai/prompt/" + q
                + "?width=" + width + "&height=" + height + "&nologo=true&seed=" + seed;
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(20000);
            c.setReadTimeout(150000);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Accept", "image/*,*/*;q=0.8");
            c.setInstanceFollowRedirects(true);
            int code = c.getResponseCode();
            if (code != 200) throw new IOException("生图服务返回 HTTP " + code);
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            in.close();
            byte[] data = bos.toByteArray();
            if (data.length < 2000) throw new IOException("返回的图片数据异常");
            return data;
        } finally {
            if (c != null) c.disconnect();
        }
    }
}
