package org.json;
import java.util.*;
public class JSONObject {
    public static final Object NULL = new Object() { public String toString() { return "null"; } };
    final Map<String, Object> all = new LinkedHashMap<String, Object>();
    public JSONObject() {}
    public JSONObject(String s) throws JSONException { Object o = new Reader(s).value(); if (!(o instanceof JSONObject)) throw new JSONException("no object"); all.putAll(((JSONObject) o).all); }
    public JSONObject put(String k, Object v) throws JSONException { if (v == null) all.remove(k); else all.put(k, v); return this; }
    public JSONObject put(String k, int v) throws JSONException { all.put(k, v); return this; }
    public JSONObject put(String k, long v) throws JSONException { all.put(k, v); return this; }
    public JSONObject put(String k, double v) throws JSONException { all.put(k, v); return this; }
    public JSONObject put(String k, boolean v) throws JSONException { all.put(k, v); return this; }
    public boolean has(String k) { return all.containsKey(k); }
    public Object get(String k) throws JSONException { Object o = all.get(k); if (o == null) throw new JSONException("no " + k); return o; }
    public Object opt(String k) { return all.get(k); }
    public String getString(String k) throws JSONException { return String.valueOf(get(k)); }
    public String optString(String k) { return optString(k, ""); }
    public String optString(String k, String or) { Object o = all.get(k); return o == null ? or : String.valueOf(o); }
    public boolean optBoolean(String k) { return Boolean.TRUE.equals(all.get(k)); }
    public int optInt(String k) { return all.get(k) instanceof Number ? ((Number) all.get(k)).intValue() : 0; }
    public long optLong(String k) { return all.get(k) instanceof Number ? ((Number) all.get(k)).longValue() : 0; }
    public long getLong(String k) throws JSONException { get(k); return optLong(k); }
    public Object remove(String k) { return all.remove(k); }
    public double optDouble(String k) { return all.get(k) instanceof Number ? ((Number) all.get(k)).doubleValue() : Double.NaN; }
    public JSONArray optJSONArray(String k) { return all.get(k) instanceof JSONArray ? (JSONArray) all.get(k) : null; }
    public Iterator<String> keys() { return all.keySet().iterator(); }
    public static String quote(String s) { StringBuilder b = new StringBuilder("\""); for (char c : s.toCharArray()) { if (c == '"' || c == '\\') b.append('\\').append(c); else if (c < 32) b.append(String.format("\\u%04x", (int) c)); else b.append(c); } return b.append('"').toString(); }
    static String text(Object o) { return o instanceof String ? quote((String) o) : String.valueOf(o); }
    public String toString() { StringBuilder b = new StringBuilder("{"); for (Map.Entry<String, Object> e : all.entrySet()) b.append(b.length() > 1 ? "," : "").append(quote(e.getKey())).append(':').append(text(e.getValue())); return b.append("}").toString(); }
    static final class Reader {
        private final String s; private int at;
        Reader(String s) { this.s = s; }
        private char next() throws JSONException { while (at < s.length() && s.charAt(at) <= ' ') at++; if (at >= s.length()) throw new JSONException("over"); return s.charAt(at); }
        Object value() throws JSONException {
            char c = next();
            if (c == '{') { at++; JSONObject o = new JSONObject(); if (next() == '}') { at++; return o; } while (true) { String k = (String) value(); if (next() != ':') throw new JSONException(":"); at++; o.all.put(k, value()); char d = next(); at++; if (d == '}') return o; if (d != ',') throw new JSONException(","); } }
            if (c == '[') { at++; JSONArray a = new JSONArray(); if (next() == ']') { at++; return a; } while (true) { a.all.add(value()); char d = next(); at++; if (d == ']') return a; if (d != ',') throw new JSONException(","); } }
            if (c == '"') { StringBuilder b = new StringBuilder(); at++; for (; s.charAt(at) != '"'; at++) { char d = s.charAt(at); if (d == '\\') { d = s.charAt(++at); if (d == 'u') { b.append((char) Integer.parseInt(s.substring(at + 1, at + 5), 16)); at += 4; } else b.append(d == 'n' ? '\n' : d == 't' ? '\t' : d); } else b.append(d); } at++; return b.toString(); }
            int from = at; while (at < s.length() && ",]} \n".indexOf(s.charAt(at)) < 0) at++;
            String w = s.substring(from, at);
            if (w.equals("true")) return true; if (w.equals("false")) return false; if (w.equals("null")) return NULL;
            try { return w.contains(".") ? (Object) Double.valueOf(w) : (Object) Long.valueOf(w); } catch (NumberFormatException e) { throw new JSONException(w); }
        }
    }
}
