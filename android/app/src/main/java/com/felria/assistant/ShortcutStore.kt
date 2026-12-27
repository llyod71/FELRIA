package com.felria.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal class ShortcutStore(context:Context) {
    private val prefs=context.getSharedPreferences("private_shortcuts_v1",Context.MODE_PRIVATE)
    fun read():List<PersonalShortcut> {
        val data=prefs.getString("entries",null) ?: return emptyList()
        val array=JSONArray(ShortcutCipher.open(data))
        return (0 until array.length()).map {
            val obj=array.getJSONObject(it)
            PersonalShortcut(obj.getString("names").split(','), obj.getString("steps"))
        }
    }
    fun write(items:List<PersonalShortcut>) {
        val array=JSONArray()
        items.forEach { array.put(JSONObject().put("names",it.names.joinToString(",")).put("steps",it.script)) }
        val editor=prefs.edit()
        if(items.isEmpty()) editor.remove("entries")
        else editor.putString("entries",ShortcutCipher.seal(array.toString()))
        check(editor.commit())
    }
}
