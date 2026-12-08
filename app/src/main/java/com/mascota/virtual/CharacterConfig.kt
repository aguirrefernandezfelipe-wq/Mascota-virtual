package com.mascota.virtual

import android.content.Context
import android.graphics.Color

/** El personaje que arma cada usuario. Se guarda en el celular (sin internet). */
data class CharacterConfig(
    val species: Int = PERSONA,
    val bodyColor: Int = 1,
    val hairStyle: Int = 0,
    val hairColor: Int = 0,
    val outfitColor: Int = 0,
    val eyes: Int = 0,
    val accessory: Int = 0,
    val name: String = "Mascota",
    val size: Int = 22,
    val eyeColor: Int = 0,
    val artStyle: Int = 0
) {
    val isPerson: Boolean get() = species == PERSONA
    /** Persona y "Mi foto" usan cuerpo humano (ropa + manos color piel). */
    val humanBody: Boolean get() = species == PERSONA || species == FOTO

    fun bodyColorValue(): Int = pick(if (humanBody) SKIN else FUR, bodyColor)
    fun hairColorValue(): Int = pick(HAIR_COLORS, hairColor)
    fun outfitColorValue(): Int = pick(OUTFIT, outfitColor)
    fun eyeColorValue(): Int = pick(EYE_COLORS, eyeColor)

    fun save(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("species", species).putInt("bodyColor", bodyColor)
            .putInt("hairStyle", hairStyle).putInt("hairColor", hairColor)
            .putInt("outfitColor", outfitColor).putInt("eyes", eyes)
            .putInt("accessory", accessory).putString("name", name).putInt("size", size).putInt("eyeColor", eyeColor).putInt("artStyle", artStyle)
            .apply()
    }

    companion object {
        private const val PREFS = "personaje"

        const val PERSONA = 0
        const val PERRO = 1
        const val GATO = 2
        const val CONEJO = 3
        const val OSO = 4
        const val FOTO = 5
        const val FOTO_CUERPO = 6
        const val OFICIAL = 7

        const val STYLE_3D = 0
        const val STYLE_ANIME = 1
        const val STYLE_CARTOON = 2
        const val STYLE_KAWAII = 3
        val ART_STYLES = listOf("Animación 3D", "Anime", "Caricatura clásica", "Kawaii")

        /** Bailes originales. */
        val DANCES = listOf("Robot 🤖", "Ola 🌊", "Saltos 🦘", "Giro 🌀", "Disco 🕺", "Pasito 👏")

        const val SIZE_MIN = 12
        const val SIZE_MAX = 40

        val SPECIES = listOf("Persona", "Perro", "Gato", "Conejo", "Oso", "Mi cara", "Mi cuerpo", "Oficial 3D")
        val HAIR_STYLES = listOf("Corto", "Largo", "Puntas", "Moño", "Calvo")
        val EYES = listOf("Normales", "Grandes", "Felices", "Serios")
        val ACCESSORIES = listOf("Nada", "Lentes", "Lentes de sol", "Jockey", "Gorro", "Corona")

        val SKIN = colors("#FFE0C4", "#F5C9A0", "#D9A273", "#B07A4F", "#7A4E2E")
        val FUR = colors("#C98B5A", "#F2F2F2", "#3B3B3B", "#F4A640", "#9AA3AD", "#7ED6A5", "#F7A8C8")
        val HAIR_COLORS = colors("#2B1B12", "#5A3A22", "#C9A26B", "#B5482E", "#9E9E9E", "#3A6FD8")
        val EYE_COLORS = colors("#6B4226", "#3A7BD5", "#3FA34D", "#C98A2B", "#2B2B2B", "#8E5BD8")
        val OUTFIT = colors("#D32F2F", "#1E88E5", "#43A047", "#212121", "#FFB300", "#8E24AA", "#FFFFFF")

        private fun colors(vararg hex: String) = hex.map { Color.parseColor(it) }
        private fun pick(list: List<Int>, i: Int) = list[i.coerceIn(0, list.size - 1)]

        fun load(context: Context): CharacterConfig {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val d = CharacterConfig()
            return CharacterConfig(
                species = p.getInt("species", d.species),
                bodyColor = p.getInt("bodyColor", d.bodyColor),
                hairStyle = p.getInt("hairStyle", d.hairStyle),
                hairColor = p.getInt("hairColor", d.hairColor),
                outfitColor = p.getInt("outfitColor", d.outfitColor),
                eyes = p.getInt("eyes", d.eyes),
                accessory = p.getInt("accessory", d.accessory),
                name = p.getString("name", d.name) ?: d.name,
                size = p.getInt("size", d.size),
                eyeColor = p.getInt("eyeColor", d.eyeColor),
                artStyle = p.getInt("artStyle", d.artStyle)
            )
        }
    }
}
