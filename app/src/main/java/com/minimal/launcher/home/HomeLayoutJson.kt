package com.minimal.launcher.home

import org.json.JSONArray
import org.json.JSONObject

object HomeLayoutJson {
    fun encode(layout: HomeLayout): String {
        val arr = JSONArray()
        layout.items.forEach { pl ->
            val o = JSONObject()
            when (val i = pl.item) {
                is AppItem -> o.put("t", "app").put("key", i.key)
                is FolderItem -> o.put("t", "folder").put("id", i.id).put("name", i.name)
                    .put("apps", JSONArray().apply { i.apps.forEach { put(it) } })
            }
            when (val l = pl.loc) {
                is Loc.Page -> o.put("p", l.page).put("x", l.x).put("y", l.y)
                is Loc.Dock -> o.put("dock", true).put("x", l.x)
            }
            arr.put(o)
        }
        return JSONObject().put("pages", layout.pageCount).put("items", arr).toString()
    }

    fun decode(json: String): HomeLayout {
        val root = JSONObject(json)
        val arr = root.getJSONArray("items")
        val items = (0 until arr.length()).mapNotNull { idx ->
            val o = arr.getJSONObject(idx)
            val item: HomeItem = when (o.optString("t")) {
                "app" -> AppItem(o.getString("key"))
                "folder" -> {
                    val a = o.getJSONArray("apps")
                    FolderItem(o.getString("id"), o.optString("name"), (0 until a.length()).map { a.getString(it) })
                }
                else -> return@mapNotNull null
            }
            val loc: Loc = if (o.optBoolean("dock")) Loc.Dock(o.getInt("x")) else Loc.Page(o.getInt("p"), o.getInt("x"), o.getInt("y"))
            Placed(item, loc)
        }
        return HomeLayout(items, root.optInt("pages", 1).coerceAtLeast(1))
    }
}
