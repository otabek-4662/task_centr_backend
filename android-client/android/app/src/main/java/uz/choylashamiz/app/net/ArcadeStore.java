package uz.choylashamiz.app.net;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.DigestOutputStream;
import java.util.*;
import org.json.*;
import okio.ByteString;

/** APK-pinned metadata only. Disk keys are content hashes, never user-provided paths. */
final class ArcadeStore {
    static final class Asset {
        final String path, sha;
        final long size;
        final File file;
        Asset(File root, String path, JSONObject meta) throws Exception {
            this.path = path;
            sha = meta.getString("sha");
            size = meta.getLong("size");
            if (!path.matches("games\\.js|arcade/[A-Za-z0-9_./-]+") || path.contains("..") ||
                path.contains("//") || !sha.matches("[a-f0-9]{64}") || size <= 0 || size > 64L*1024*1024)
                throw new IOException("INDEX");
            file = new File(root, sha);
        }
        boolean present() { return file.isFile() && file.length() == size; }
        boolean valid(StreamFiles.Guard guard) throws Exception {
            if (!present()) return false;
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = new FileInputStream(file)) {
                byte[] buf = new byte[32768];
                int n;
                while ((n=in.read(buf)) != -1) {
                    guard.check();
                    digest.update(buf,0,n);
                }
            }
            if (sha.equals(ByteString.of(digest.digest()).hex())) return true;
            if (!file.delete()) throw new IOException("SPACE");
            return false;
        }
        void install(InputStream stream, StreamFiles.Guard guard, StreamFiles.Progress progress) throws Exception {
            File temp = File.createTempFile("load-", ".part", file.getParentFile());
            try {
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                try (OutputStream out = new DigestOutputStream(new FileOutputStream(temp),digest)) {
                    StreamFiles.copy(stream,out,size,size,guard,progress);
                }
                if (!sha.equals(ByteString.of(digest.digest()).hex())) throw new IOException("CHANGED");
                guard.check();
                if (!temp.renameTo(file)) throw new IOException("SPACE");
            } finally {
                if (temp.exists()) temp.delete();
            }
        }
    }

    static final class Game {
        final String id, title, entry, origin;
        final JSONObject meta;
        final Map<String,Asset> assets = new LinkedHashMap<>();
        Game(JSONObject info, Map<String,Asset> files) throws Exception {
            meta=info;
            id=info.getString("id");
            title=info.getString("title");
            entry=info.getString("entry");
            if (!id.matches("[a-z0-9-]+")) throw new IOException("INDEX");
            origin="https://"+id+".arcade.invalid/";
            JSONArray paths=info.getJSONArray("assets");
            for(int i=0;i<paths.length();i++) {
                String path=paths.getString(i);
                if(!files.containsKey(path)) throw new IOException("INDEX");
                assets.put(path,files.get(path));
            }
            if(!assets.containsKey(entry)) throw new IOException("INDEX");
        }
        long missing() {
            long total=0;
            Set<String> seen=new HashSet<>();
            for(Asset a:assets.values()) if(!a.present() && seen.add(a.sha)) total+=a.size;
            return total;
        }
        String path(String url) {
            if (!url.startsWith(origin)) return "";
            String path=url.substring(origin.length()).split("[?#]",2)[0];
            return assets.containsKey(path) || (entry.equals("games.js") &&
                    (path.equals("start.html") || path.equals("style.css"))) ? path : "";
        }
    }

    private final Map<String,Game> games=new LinkedHashMap<>();
    private final File root;
    ArcadeStore(File cache, InputStream index) throws Exception {
        root=new File(cache,"arcade-v1");
        StringBuilder text=new StringBuilder();
        try(BufferedReader in=new BufferedReader(new InputStreamReader(index,StandardCharsets.UTF_8))) {
            for(String line;(line=in.readLine())!=null;)text.append(line);
        }
        JSONObject manifest=new JSONObject(text.toString()), files=manifest.getJSONObject("files");
        Map<String,Asset> map=new HashMap<>();
        for(Iterator<String> it=files.keys();it.hasNext();) {
            String name=it.next();
            map.put(name,new Asset(root,name,files.getJSONObject(name)));
        }
        JSONArray catalog=manifest.getJSONArray("games");
        for(int i=0;i<catalog.length();i++){
            Game game=new Game(catalog.getJSONObject(i),map);
            games.put(game.id,game);
        }
    }
    Game game(String id) throws IOException {
        Game game=games.get(id);
        if(game==null)throw new IOException("INDEX");
        return game;
    }
    JSONArray catalog() throws Exception {
        JSONArray result=new JSONArray();
        for(Game game:games.values()) {
            JSONObject item=new JSONObject();
            for(String k:new String[]{"id","title","icon","tag","desc"})item.put(k,game.meta.getString(k));
            result.put(item.put("missing",game.missing()));
        }
        return result;
    }
    long used(boolean clear) throws IOException {
        long bytes=0;
        File[] files=root.listFiles();
        if(files!=null)for(File file:files) {
            if(clear || file.getName().endsWith(".part")) {
                if(!file.delete() && file.exists())throw new IOException("SPACE");
            } else bytes+=file.length();
        }
        return bytes;
    }
    void ensureSpace(long size) throws IOException {
        if ((!root.isDirectory() && !root.mkdirs()) || root.getUsableSpace()<size+4*1024*1024)
            throw new IOException("SPACE");
    }
}
