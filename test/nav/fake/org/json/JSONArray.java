package org.json;
import java.util.*;
public class JSONArray {
    final List<Object> all = new ArrayList<Object>();
    public JSONArray() {}
    public JSONArray(Collection<?> c) { all.addAll(c); }
    public JSONArray(String s) throws JSONException { JSONObject.Reader r = new JSONObject.Reader(s); Object o = r.value(); if (!(o instanceof JSONArray)) throw new JSONException("no array"); all.addAll(((JSONArray) o).all); }
    public int length() { return all.size(); }
    public Object get(int i) throws JSONException { if (i >= all.size()) throw new JSONException("no " + i); return all.get(i); }
    public JSONObject getJSONObject(int i) throws JSONException { return (JSONObject) get(i); }
    public JSONObject optJSONObject(int i) { return i < all.size() && all.get(i) instanceof JSONObject ? (JSONObject) all.get(i) : null; }
    public String getString(int i) throws JSONException { return String.valueOf(get(i)); }
    public String optString(int i) { return i < all.size() ? String.valueOf(all.get(i)) : ""; }
    public JSONArray put(Object o) { all.add(o); return this; }
    public Object remove(int i) { return all.remove(i); }
    public String toString() { StringBuilder b = new StringBuilder("["); for (Object o : all) b.append(b.length() > 1 ? "," : "").append(JSONObject.text(o)); return b.append("]").toString(); }
}
