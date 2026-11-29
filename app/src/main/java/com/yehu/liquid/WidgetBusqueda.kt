package com.yehu.liquid

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/* Widget de búsqueda de cristal: tocar la píldora abre Liquid escribiendo; el botón de colores, Llamar a Liquid */
class WidgetBusqueda : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, gestor: AppWidgetManager, ids: IntArray) {
        fun abrir(accion: String, codigo: Int) = PendingIntent.getActivity(
            ctx, codigo, Intent(ctx, MainActivity::class.java).setAction(accion).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        ids.forEach { id ->
            val v = RemoteViews(ctx.packageName, R.layout.widget_busqueda)
            v.setOnClickPendingIntent(R.id.buscar, abrir("com.yehu.liquid.BUSCAR", 1))
            v.setOnClickPendingIntent(R.id.llamar, abrir("com.yehu.liquid.LLAMAR", 2))
            gestor.updateAppWidget(id, v)
        }
    }
}
