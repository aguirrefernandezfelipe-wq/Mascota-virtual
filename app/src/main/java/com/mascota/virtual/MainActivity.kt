package com.mascota.virtual

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar

/** Pantalla principal: editor de la mascota + recordatorios y alarmas. */
class MainActivity : Activity() {

    companion object {
        private const val PICK_FACE = 42
        private const val PICK_BODY = 43
        private const val REQ_ACTIVITY = 7

        // Paleta: oscuro minimalista con acento degradado
        private val BG = Color.parseColor("#0E0F1A")
        private val CARD = Color.parseColor("#1A1C2B")
        private val CHIP = Color.parseColor("#24273A")
        private val TEXT = Color.WHITE
        private val SUB = Color.parseColor("#9AA0B8")
        private val A1 = Color.parseColor("#7C5CFF")
        private val A2 = Color.parseColor("#FF5CA8")
    }

    private var config = CharacterConfig()
    private lateinit var preview: CharacterPreview
    private lateinit var options: LinearLayout
    private lateinit var nameField: EditText
    private lateinit var petTab: LinearLayout
    private lateinit var remTab: LinearLayout
    private lateinit var ownerTab: LinearLayout
    private lateinit var dayTab: LinearLayout
    private lateinit var famTab: LinearLayout
    private var famUnlocked = false
    private var owner = OwnerProfile()
    private lateinit var remList: LinearLayout
    private lateinit var tabButtons: List<TextView>
    private var hasOfficial = false

    private val dp: Float get() = resources.displayMetrics.density
    private fun px(v: Int) = (v * dp).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = BG
        window.navigationBarColor = BG

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        config = CharacterConfig.load(this)
        hasOfficial = PetSprites(this).available
        if (!hasOfficial && config.species == CharacterConfig.OFICIAL) {
            config = config.copy(species = CharacterConfig.PERSONA)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(24), px(20), px(32))
        }
        root.addView(text("MASCOTA VIRTUAL", 12f, SUB).apply { letterSpacing = 0.25f })
        root.addView(text("Tu compañero", 30f, TEXT, bold = true).apply {
            setPadding(0, px(2), 0, px(16))
        })

        // Pestañas
        val tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(CARD, 24)
            setPadding(px(4), px(4), px(4), px(4))
        }
        tabButtons = listOf("Mascota", "Sobre ti", "Tu día", "Avisos", "Familia").mapIndexed { i, label ->
            text(label, 15f, TEXT, bold = true).apply {
                gravity = Gravity.CENTER
                setPadding(0, px(10), 0, px(10))
                setOnClickListener { showTab(i) }
            }.also { tabs.addView(it, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)) }
        }
        root.addView(tabs)
        root.addView(space(18))

        owner = OwnerProfile.load(this)
        petTab = buildPetTab()
        ownerTab = buildOwnerTab()
        dayTab = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        remTab = buildRemindersTab()
        famTab = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(petTab)
        root.addView(ownerTab)
        root.addView(dayTab)
        root.addView(remTab)
        root.addView(famTab)
        ParentService.start(this)
        Routine.scheduleAll(this)
        showTab(intent?.getIntExtra("tab", 0) ?: 0)

        setContentView(ScrollView(this).apply {
            setBackgroundColor(BG)
            isFillViewport = true
            addView(root)
        })
    }

    private fun showTab(i: Int) {
        petTab.visibility = if (i == 0) View.VISIBLE else View.GONE
        ownerTab.visibility = if (i == 1) View.VISIBLE else View.GONE
        dayTab.visibility = if (i == 2) View.VISIBLE else View.GONE
        remTab.visibility = if (i == 3) View.VISIBLE else View.GONE
        famTab.visibility = if (i == 4) View.VISIBLE else View.GONE
        tabButtons.forEachIndexed { idx, tv ->
            tv.background = if (idx == i) gradient(20) else null
            tv.setTextColor(if (idx == i) TEXT else SUB)
            tv.textSize = 12f
        }
        if (i == 2) renderDay(fetch = true)
        if (i == 3) renderReminders()
        if (i == 4) openFamily()
    }

    // =====================================================================
    // Pestaña: Mi mascota
    // =====================================================================

    private fun buildPetTab(): LinearLayout {
        val tab = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // Vista previa en una tarjeta con degradado suave
        val card = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#2A2160"), Color.parseColor("#1A1C2B"), Color.parseColor("#3A1D3F"))
            ).apply { cornerRadius = 28 * dp }
        }
        preview = CharacterPreview(this)
        preview.renderer.config = config
        preview.renderer.face = FacePhoto.load(this)
        preview.renderer.body = BodyPhoto.load(this)
        card.addView(preview, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, px(250)
        ).apply { setMargins(0, px(10), 0, px(10)) })
        tab.addView(card)
        tab.addView(text("Toca la mascota para que salte", 12f, SUB).apply {
            gravity = Gravity.CENTER
            setPadding(0, px(8), 0, px(6))
        })

        nameField = input("Nombre de tu mascota").apply { setText(config.name) }
        tab.addView(label("Nombre"))
        tab.addView(nameField)

        // Tamaño (tope: 10% de la pantalla)
        val sizeLabel = label("Tamaño · ${config.size}%")
        tab.addView(sizeLabel)
        tab.addView(SeekBar(this).apply {
            min = CharacterConfig.SIZE_MIN
            max = CharacterConfig.SIZE_MAX
            progress = config.size.coerceIn(CharacterConfig.SIZE_MIN, CharacterConfig.SIZE_MAX)
            progressTintList = ColorStateList.valueOf(A2)
            thumbTintList = ColorStateList.valueOf(TEXT)
            progressBackgroundTintList = ColorStateList.valueOf(CHIP)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, value: Int, fromUser: Boolean) {
                    config = config.copy(size = value)
                    sizeLabel.text = "Tamaño · $value%"
                }
                override fun onStartTrackingTouch(sb: SeekBar) {}
                override fun onStopTrackingTouch(sb: SeekBar) {}
            })
        })

        options = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tab.addView(options)
        buildOptions()

        // Bailes
        tab.addView(label("Bailes (toca para ver)"))
        val danceRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        CharacterConfig.DANCES.forEachIndexed { i, name ->
            danceRow.addView(chip(name, false) {
                preview.dance(i)
                PetService.instance?.danceNow(i)
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = px(8) })
        }
        tab.addView(scrollRow(danceRow))
        tab.addView(hint("También baila sola cuando suena música en tu celular 🎶"))

        tab.addView(space(24))
        tab.addView(primaryButton("Guardar y activar") {
            config = config.copy(name = nameField.text.toString().trim().ifEmpty { "Mascota" })
            config.save(this)
            startPet()
        })
        tab.addView(space(10))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(ghostButton("Quitar mascota") {
            stopService(Intent(this, PetService::class.java))
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = px(8) })
        row.addView(ghostButton("Reaccionar a apps") {
            Toast.makeText(this, "Busca \"Mascota Virtual\" y activa el acceso al uso", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        tab.addView(row)
        return tab
    }

    private fun buildOptions() {
        options.removeAllViews()
        val species = if (hasOfficial) CharacterConfig.SPECIES else CharacterConfig.SPECIES.dropLast(1)
        textRow("Tipo", species, config.species) { config.copy(species = it) }

        when (config.species) {
            CharacterConfig.OFICIAL -> {
                options.addView(hint("Usa el personaje 3D incluido en la app."))
                return
            }
            CharacterConfig.FOTO_CUERPO -> {
                options.addView(label("Tu foto de cuerpo completo"))
                options.addView(hint("De pie, cuerpo entero y fondo despejado. El fondo se quita solo, dentro del celular."))
                options.addView(space(8))
                options.addView(ghostButton(if (preview.renderer.body == null) "Elegir foto" else "Cambiar foto") {
                    pickPhoto(PICK_BODY)
                })
                return
            }
            CharacterConfig.FOTO -> {
                options.addView(label("Tu foto"))
                options.addView(hint("Se busca la cara automáticamente."))
                options.addView(space(8))
                options.addView(ghostButton(if (preview.renderer.face == null) "Elegir foto" else "Cambiar foto") {
                    pickPhoto(PICK_FACE)
                })
                colorRow("Manos", CharacterConfig.SKIN, config.bodyColor) { config.copy(bodyColor = it) }
                colorRow("Ropa", CharacterConfig.OUTFIT, config.outfitColor) { config.copy(outfitColor = it) }
                textRow("Accesorio", listOf("Nada", "Jockey", "Gorro", "Corona"),
                    config.accessory, ids = listOf(0, 3, 4, 5)) { config.copy(accessory = it) }
                return
            }
        }

        textRow("Estilo", CharacterConfig.ART_STYLES, config.artStyle) { config.copy(artStyle = it) }
        val person = config.isPerson
        colorRow(if (person) "Piel" else "Pelaje",
            if (person) CharacterConfig.SKIN else CharacterConfig.FUR, config.bodyColor) {
            config.copy(bodyColor = it)
        }
        if (person) {
            textRow("Peinado", CharacterConfig.HAIR_STYLES, config.hairStyle) { config.copy(hairStyle = it) }
            colorRow("Color de pelo", CharacterConfig.HAIR_COLORS, config.hairColor) { config.copy(hairColor = it) }
        }
        colorRow(if (person) "Ropa" else "Collar", CharacterConfig.OUTFIT, config.outfitColor) {
            config.copy(outfitColor = it)
        }
        textRow("Ojos", CharacterConfig.EYES, config.eyes) { config.copy(eyes = it) }
        colorRow("Color de ojos", CharacterConfig.EYE_COLORS, config.eyeColor) { config.copy(eyeColor = it) }
        textRow("Accesorio", CharacterConfig.ACCESSORIES, config.accessory) { config.copy(accessory = it) }
    }

    private fun refresh() {
        preview.renderer.config = config
        buildOptions()
    }

    private fun textRow(
        title: String, items: List<String>, selected: Int,
        ids: List<Int>? = null, onPick: (Int) -> CharacterConfig
    ) {
        options.addView(label(title))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        items.forEachIndexed { idx, txt ->
            val i = ids?.getOrNull(idx) ?: idx
            row.addView(chip(txt, i == selected) { config = onPick(i); refresh() },
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = px(8) })
        }
        options.addView(scrollRow(row))
    }

    private fun colorRow(title: String, colors: List<Int>, selected: Int, onPick: (Int) -> CharacterConfig) {
        options.addView(label(title))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        colors.forEachIndexed { i, color ->
            val sel = i == selected
            row.addView(View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(color)
                    setStroke(px(if (sel) 3 else 1), if (sel) A2 else Color.parseColor("#3A3D52"))
                }
                setOnClickListener { config = onPick(i); refresh() }
            }, LinearLayout.LayoutParams(px(38), px(38)).apply { marginEnd = px(10) })
        }
        options.addView(scrollRow(row))
    }

    // =====================================================================
    // Pestaña: Sobre ti (lo que la mascota sabe de su dueño)
    // =====================================================================

    private fun buildOwnerTab(): LinearLayout {
        val tab = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tab.addView(text("Cuéntale de ti", 22f, TEXT, bold = true))
        tab.addView(hint("Así tu mascota te conoce y te habla por tu nombre. Todo queda guardado solo en tu celular 🔒"))

        val nameIn = input("Ej: Felipe").apply { setText(owner.name) }
        tab.addView(label("¿Cómo te llamas?"))
        tab.addView(nameIn)

        val nickIn = input("Ej: Feli, jefe, compadre").apply { setText(owner.nicknames) }
        tab.addView(label("Apodos (separados por coma)"))
        tab.addView(nickIn)

        val foodIn = input("Ej: completos, sushi, asado").apply { setText(owner.food) }
        tab.addView(label("¿Qué te gusta comer?"))
        tab.addView(foodIn)

        // Cumpleaños
        var birthday = owner.birthday
        tab.addView(label("Tu cumpleaños"))
        val bdayBtn = ghostButton(birthdayText(birthday)) {}
        bdayBtn.setOnClickListener {
            val d = birthday.split("-").mapNotNull { it.toIntOrNull() }
            val day = d.getOrNull(0) ?: 1
            val month = (d.getOrNull(1) ?: 1) - 1
            DatePickerDialog(this, android.R.style.Theme_Material_Dialog_Alert, { _, _, m, dd ->
                birthday = "%02d-%02d".format(dd, m + 1)
                bdayBtn.text = birthdayText(birthday)
            }, 2000, month, day).show()
        }
        tab.addView(bdayBtn)

        // Horarios
        var wake = owner.wakeH to owner.wakeM
        var sleep = owner.sleepH to owner.sleepM
        val times = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val wakeCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val sleepCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        wakeCol.addView(label("Me levanto"))
        val wakeBtn = ghostButton("☀️  " + hm(wake)) {}
        wakeBtn.setOnClickListener {
            pickTime(wake) { wake = it; wakeBtn.text = "☀️  " + hm(it) }
        }
        wakeCol.addView(wakeBtn)
        sleepCol.addView(label("Me acuesto"))
        val sleepBtn = ghostButton("🌙  " + hm(sleep)) {}
        sleepBtn.setOnClickListener {
            pickTime(sleep) { sleep = it; sleepBtn.text = "🌙  " + hm(it) }
        }
        sleepCol.addView(sleepBtn)
        times.addView(wakeCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = px(8) })
        times.addView(sleepCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        tab.addView(times)

        // Comidas
        var meals = owner.mealReminders
        tab.addView(label("¿Te pregunta si almorzaste y cenaste? (13:30 y 20:30)"))
        tab.addView(segmented(listOf("Sí", "No"), if (meals) 0 else 1) { meals = it == 0 })

        // Clima
        val cityIn = input("Ej: Santiago, Viña del Mar").apply { setText(Weather.city(this@MainActivity)) }
        tab.addView(label("Tu ciudad (para el clima)"))
        tab.addView(cityIn)

        // Manejo
        tab.addView(label("Aviso al manejar"))
        tab.addView(hint("Si vas en auto y abres WhatsApp, Instagram u otra app que distrae, te recuerda no usar el celular. En Waze, Maps, DiDi o inDrive no dice nada."))
        tab.addView(space(8))
        tab.addView(segmented(listOf("Activado", "Desactivado"), if (Driving.enabled(this)) 0 else 1) {
            if (it == 0) {
                Driving.setEnabled(this, true)
                if (!Driving.hasPermission(this) && Build.VERSION.SDK_INT >= 29) {
                    requestPermissions(arrayOf(android.Manifest.permission.ACTIVITY_RECOGNITION), REQ_ACTIVITY)
                }
            } else {
                Driving.setEnabled(this, false)
            }
        })

        // Medicamentos
        tab.addView(label("Medicamentos"))
        tab.addView(hint("Te pregunta \"¿Tomaste tus medicamentos?\" con botones Sí / Más tarde."))
        tab.addView(space(8))
        val medsIn = input("Nombre (opcional). Ej: vitaminas").apply { setText(owner.medsName) }
        tab.addView(medsIn)
        val medTimes = owner.medTimes().toMutableList()
        val medsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun renderMeds() {
            medsRow.removeAllViews()
            medTimes.sortBy { it.first * 60 + it.second }
            medTimes.forEach { t ->
                medsRow.addView(chip("💊 ${hm(t)}  ✕", true) {}.apply {
                    setOnClickListener { medTimes.remove(t); renderMeds() }
                }, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = px(8) })
            }
            medsRow.addView(chip("+ Hora", false) {
                pickTime(8 to 0) { t -> if (t !in medTimes) medTimes += t; renderMeds() }
            })
        }
        renderMeds()
        tab.addView(space(10))
        tab.addView(scrollRow(medsRow))

        tab.addView(space(24))
        tab.addView(primaryButton("Guardar") {
            owner = OwnerProfile(
                name = nameIn.text.toString().trim(),
                nicknames = nickIn.text.toString().trim(),
                food = foodIn.text.toString().trim(),
                birthday = birthday,
                wakeH = wake.first, wakeM = wake.second,
                sleepH = sleep.first, sleepM = sleep.second,
                mealReminders = meals,
                medsName = medsIn.text.toString().trim(),
                medsTimes = medTimes.joinToString(",") { hm(it) }
            )
            owner.save(this)
            Routine.scheduleAll(this)
            val city = cityIn.text.toString().trim()
            if (city.isNotEmpty() && city != Weather.city(this)) {
                Weather.setCity(this, city) { _, msg -> Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
            }
            PetService.instance?.reloadOwner()
            val who = owner.callName()
            Toast.makeText(this, if (who.isEmpty()) "Guardado 🐾" else "¡Listo, $who! Ya te conozco mejor 🐾", Toast.LENGTH_LONG).show()
        })
        return tab
    }

    private fun hm(t: Pair<Int, Int>) = "%02d:%02d".format(t.first, t.second)

    private fun birthdayText(b: String): String {
        val months = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio",
            "agosto", "septiembre", "octubre", "noviembre", "diciembre")
        val d = b.split("-").mapNotNull { it.toIntOrNull() }
        return if (d.size == 2 && d[1] in 1..12) "🎂  ${d[0]} de ${months[d[1] - 1]}" else "🎂  Elegir fecha"
    }

    private fun pickTime(start: Pair<Int, Int>, onSet: (Pair<Int, Int>) -> Unit) {
        TimePickerDialog(this, android.R.style.Theme_Material_Dialog_Alert, { _, h, m ->
            onSet(h to m)
        }, start.first, start.second, true).show()
    }

    // =====================================================================
    // Pestaña: Tu día (pantalla, clima, manejo, lo aprendido)
    // =====================================================================

    private fun renderDay(fetch: Boolean) {
        dayTab.removeAllViews()
        dayTab.addView(text("Tu día", 22f, TEXT, bold = true))
        dayTab.addView(space(12))

        // --- Tiempo en pantalla ---
        val screen = card()
        screen.addView(text("📱 TIEMPO EN PANTALLA", 12f, SUB, bold = true).apply { letterSpacing = 0.1f })
        if (!AppWatcher.hasPermission(this)) {
            screen.addView(space(8))
            screen.addView(text("Activa \"Acceso al uso\" para verlo.", 14f, TEXT))
            screen.addView(space(8))
            screen.addView(ghostButton("Activar") { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) })
        } else {
            val apps = ScreenTime.today(this)
            val total = apps.sumOf { it.ms }
            screen.addView(text(ScreenTime.fmt(total), 34f, TEXT, bold = true))
            screen.addView(text("Promedio de la semana: ${ScreenTime.fmt(ScreenTime.weekAverage(this))} al día", 13f, SUB))
            screen.addView(space(12))
            val max = apps.firstOrNull()?.ms?.coerceAtLeast(1) ?: 1
            val barMax = resources.displayMetrics.widthPixels - px(110)
            apps.take(5).forEach { a ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                row.addView(text(a.label, 14f, TEXT), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(text(ScreenTime.fmt(a.ms), 13f, SUB))
                screen.addView(row)
                screen.addView(View(this).apply { background = gradient(4) },
                    LinearLayout.LayoutParams(((barMax * a.ms) / max).toInt().coerceAtLeast(px(6)), px(6)).apply {
                        setMargins(0, px(4), 0, px(10))
                    })
            }
        }
        dayTab.addView(screen)
        dayTab.addView(space(12))

        // --- Clima ---
        val wx = card()
        wx.addView(text("🌦️ CLIMA", 12f, SUB, bold = true).apply { letterSpacing = 0.1f })
        if (!Weather.hasCity(this)) {
            wx.addView(space(8))
            wx.addView(text("Agrega tu ciudad en \"Sobre ti\" para recibir avisos de lluvia, calor y frío.", 14f, TEXT))
        } else {
            val f = Weather.cached(this)
            wx.addView(text(Weather.city(this), 13f, SUB))
            if (f != null) {
                val (t0, e0) = Weather.describe(f.code)
                wx.addView(text("$e0 ${f.temp}°", 34f, TEXT, bold = true))
                wx.addView(text(t0, 14f, TEXT))
                wx.addView(space(10))
                val (t1, e1) = Weather.describe(f.today.code)
                val (t2, e2) = Weather.describe(f.tomorrow.code)
                wx.addView(text("Hoy  $e1 $t1 · ${f.today.max}° / ${f.today.min}° · lluvia ${f.today.rain}%", 14f, TEXT))
                wx.addView(text("Mañana  $e2 $t2 · ${f.tomorrow.max}° / ${f.tomorrow.min}° · lluvia ${f.tomorrow.rain}%", 14f, TEXT))
            } else {
                wx.addView(text("Cargando...", 14f, SUB))
            }
            wx.addView(space(8))
            wx.addView(text("Datos del clima: Open-Meteo.com (CC BY 4.0)", 11f, SUB))
            if (fetch) {
                Thread {
                    Weather.fetch(this)
                    runOnUiThread { if (dayTab.visibility == View.VISIBLE) renderDay(fetch = false) }
                }.start()
            }
        }
        dayTab.addView(wx)
        dayTab.addView(space(12))

        // --- Manejo ---
        val drive = card()
        drive.addView(text("🚗 AVISO AL MANEJAR", 12f, SUB, bold = true).apply { letterSpacing = 0.1f })
        drive.addView(space(6))
        drive.addView(text(
            when {
                !Driving.enabled(this) -> "Desactivado (actívalo en \"Sobre ti\")"
                !Driving.hasPermission(this) -> "Falta el permiso de \"Actividad física\""
                Driving.inVehicle(this) -> "Ahora: vas en vehículo 🚗"
                else -> "Activado · ahora no vas en vehículo"
            }, 15f, TEXT
        ))
        dayTab.addView(drive)
        dayTab.addView(space(12))

        // --- Lo que aprendió ---
        val learn = card()
        learn.addView(text("🧠 LO QUE SÉ DE TI", 12f, SUB, bold = true).apply { letterSpacing = 0.1f })
        learn.addView(space(6))
        val facts = Knowledge.summary(this).toMutableList()
        Knowledge.usualWake(this)?.let { facts += "Sueles empezar el día cerca de las $it" }
        val pending = Knowledge.pendingCount(this)
        learn.addView(text(
            if (pending > 0) "Me quedan $pending preguntas para conocerte mejor" else "¡Ya respondiste todas mis preguntas! 🎉",
            13f, SUB
        ).apply { setPadding(0, 0, 0, px(8)) })
        if (pending > 0) {
            learn.addView(primaryButton("Pregúntame algo ahora") {
                val pet = PetService.instance
                if (pet == null) {
                    Toast.makeText(this, "Primero activa tu mascota en la pestaña Mascota", Toast.LENGTH_LONG).show()
                } else {
                    moveTaskToBack(true)
                    pet.askNextQuestion(force = true)
                }
            })
            learn.addView(space(10))
        }
        if (facts.isEmpty()) {
            learn.addView(text("Todavía te estoy conociendo. Te haré algunas preguntas de vez en cuando 😊", 14f, TEXT))
        } else {
            facts.forEach { learn.addView(text("• $it", 14f, TEXT).apply { setPadding(0, px(3), 0, px(3)) }) }
            learn.addView(space(8))
            learn.addView(ghostButton("Olvidar lo aprendido") {
                Knowledge.forget(this)
                renderDay(fetch = false)
            })
        }
        dayTab.addView(learn)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_ACTIVITY) {
            if (Driving.hasPermission(this)) {
                Driving.start(this)
                Toast.makeText(this, "¡Listo! Te cuidaré cuando manejes 🚗", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, "Sin ese permiso no puedo saber cuándo manejas", Toast.LENGTH_LONG).show()
            }
        }
    }

    // =====================================================================
    // Pestaña: Familia (control parental amigable)
    // =====================================================================

    /** En el celular del niño, la configuración se protege con el PIN del padre. */
    private fun openFamily() {
        val pin = Family.pin(this)
        if (Family.mode(this) == Family.NINO && pin.isNotEmpty() && !famUnlocked) {
            famTab.removeAllViews()
            famTab.addView(card().apply {
                gravity = Gravity.CENTER
                addView(text("🔒", 34f, TEXT).apply { gravity = Gravity.CENTER })
                addView(text("Solo para papá o mamá", 16f, TEXT, bold = true).apply { gravity = Gravity.CENTER })
                addView(space(10))
                val pinIn = input("PIN").apply {
                    inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
                    gravity = Gravity.CENTER
                }
                addView(pinIn)
                addView(space(10))
                addView(primaryButton("Entrar") {
                    if (pinIn.text.toString() == pin) {
                        famUnlocked = true
                        renderFamily()
                    } else {
                        Toast.makeText(this@MainActivity, "PIN incorrecto", Toast.LENGTH_SHORT).show()
                    }
                })
            })
            return
        }
        renderFamily()
    }

    private fun renderFamily() {
        famTab.removeAllViews()
        famTab.addView(text("Familia", 22f, TEXT, bold = true))
        famTab.addView(hint("La mascota acompaña al niño, juega con él y te avisa si abre algo no apto. No bloquea nada: te mantiene informado."))
        famTab.addView(label("¿De quién es este celular?"))
        famTab.addView(segmented(listOf("Solo mío", "De mi hijo/a", "Soy papá/mamá"), Family.mode(this)) {
            Family.setMode(this, it)
            if (it != Family.PADRE) ParentService.stop(this)
            famUnlocked = true
            renderFamily()
        })
        famTab.addView(space(14))
        when (Family.mode(this)) {
            Family.NINO -> renderChildSetup()
            Family.PADRE -> renderParent()
            else -> famTab.addView(card().apply {
                addView(text("Este celular lo usas tú. Elige otra opción para vincular el celular de un hijo/a con el tuyo.", 14f, TEXT))
            })
        }
    }

    private fun renderChildSetup() {
        // 1. Datos del niño y PIN
        val setup = card()
        setup.addView(text("1 · DATOS", 12f, SUB, bold = true))
        val nameIn = input("Nombre del niño/a").apply { setText(Family.childName(this@MainActivity)) }
        setup.addView(space(8))
        setup.addView(nameIn)
        setup.addView(space(8))
        val pinIn = input("PIN de 4 dígitos (para proteger esta pestaña)").apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
            setText(Family.pin(this@MainActivity))
        }
        setup.addView(pinIn)
        setup.addView(space(10))
        setup.addView(ghostButton("Guardar datos") {
            val pin = pinIn.text.toString()
            if (pin.length < 4) {
                Toast.makeText(this, "El PIN debe tener al menos 4 dígitos", Toast.LENGTH_SHORT).show()
                return@ghostButton
            }
            Family.setChildName(this, nameIn.text.toString())
            Family.setPin(this, pin)
            if (Family.code(this).isEmpty()) Family.setCode(this, Family.newCode())
            Toast.makeText(this, "Guardado 🐾", Toast.LENGTH_SHORT).show()
            renderFamily()
        })
        famTab.addView(setup)
        famTab.addView(space(12))

        // 2. Código de vinculación
        val code = Family.code(this)
        if (code.isNotEmpty()) {
            val link = card()
            link.addView(text("2 · CÓDIGO PARA EL CELULAR DEL PAPÁ/MAMÁ", 12f, SUB, bold = true))
            link.addView(space(8))
            link.addView(text(Family.pretty(code), 30f, TEXT, bold = true).apply {
                gravity = Gravity.CENTER
                letterSpacing = 0.08f
                setTextIsSelectable(true)
            })
            link.addView(hint("En el celular del papá o mamá: instala esta app → Familia → \"Soy papá/mamá\" → escribe este código. No lo compartas con nadie más."))
            link.addView(space(10))
            link.addView(ghostButton("Enviar alerta de prueba") {
                Family.alertParent(this, "✅ Prueba", "¡La vinculación funciona! 🐾", listOf("white_check_mark"))
                Toast.makeText(this, "Enviada. Debería llegar al otro celular.", Toast.LENGTH_SHORT).show()
            })
            famTab.addView(link)
            famTab.addView(space(12))

            // 3. Apps no aptas
            val apps = card()
            apps.addView(text("3 · APPS NO APTAS", 12f, SUB, bold = true))
            apps.addView(hint("Si las abre, la mascota lo invita a jugar y te llega una alerta."))
            apps.addView(space(8))
            val blocked = Family.blocked(this).toMutableSet()
            installedApps().forEach { (pkg, appLabel) ->
                apps.addView(android.widget.CheckBox(this).apply {
                    text = appLabel
                    setTextColor(TEXT)
                    buttonTintList = ColorStateList.valueOf(A2)
                    isChecked = pkg in blocked
                    setOnCheckedChangeListener { _, on ->
                        if (on) blocked += pkg else blocked -= pkg
                        Family.setBlocked(this@MainActivity, blocked.toSet())
                    }
                })
            }
            famTab.addView(apps)
            famTab.addView(space(12))
            famTab.addView(hint("Recuerda activar la mascota y el \"Acceso al uso\" en este celular. Si la apagan, te llega un aviso."))
        }
    }

    private fun installedApps(): List<Pair<String, String>> {
        val pm = packageManager
        return pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
        ).map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { it.first != packageName }
            .distinctBy { it.first }
            .sortedWith(compareByDescending<Pair<String, String>> { it.first in Family.blocked(this) }.thenBy { it.second.lowercase() })
    }

    private fun renderParent() {
        val code = Family.code(this)
        if (code.isEmpty()) {
            val link = card()
            link.addView(text("VINCULAR CON EL CELULAR DE TU HIJO/A", 12f, SUB, bold = true))
            link.addView(hint("En el celular del niño: Familia → \"De mi hijo/a\" → copia el código."))
            link.addView(space(8))
            val nameIn = input("Nombre de tu hijo/a")
            link.addView(nameIn)
            link.addView(space(8))
            val codeIn = input("Código (ej: ABCD-EFGH-JKMN)")
            link.addView(codeIn)
            link.addView(space(10))
            link.addView(primaryButton("Vincular") {
                val c = Family.normalize(codeIn.text.toString())
                if (c.length != 12) {
                    Toast.makeText(this, "El código tiene 12 letras/números", Toast.LENGTH_SHORT).show()
                    return@primaryButton
                }
                Family.setCode(this, c)
                Family.setChildName(this, nameIn.text.toString())
                ParentService.start(this)
                Toast.makeText(this, "¡Vinculado! Te llegarán las alertas 🐾", Toast.LENGTH_LONG).show()
                renderFamily()
            })
            famTab.addView(link)
            return
        }

        val kid = Family.childName(this).ifEmpty { "tu hijo/a" }
        val status = card()
        status.addView(text("👨‍👧 Vinculado con $kid", 16f, TEXT, bold = true))
        status.addView(text("Código ${Family.pretty(code)}", 13f, SUB))
        famTab.addView(status)
        famTab.addView(space(12))

        // Mensaje a través de la mascota
        val msg = card()
        msg.addView(text("💌 MENSAJE POR LA MASCOTA", 12f, SUB, bold = true))
        msg.addView(hint("La mascota de $kid lo dirá en su pantalla (llega en menos de 1 minuto)."))
        msg.addView(space(8))
        val msgIn = input("Ej: ¡A comer! 🍝")
        msg.addView(msgIn)
        msg.addView(space(8))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("¡A comer! 🍝", "A hacer las tareas 📚", "Te quiero 💚").forEach { q ->
            row.addView(chip(q, false) { msgIn.setText(q) }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = px(8) })
        }
        msg.addView(scrollRow(row))
        msg.addView(space(10))
        msg.addView(primaryButton("Enviar") {
            val text = msgIn.text.toString().trim()
            if (text.isEmpty()) return@primaryButton
            val from = owner.callName().ifEmpty { "Papá/Mamá" }
            Thread {
                val ok = Family.publish(Family.messagesTopic(code), "De $from", text)
                runOnUiThread {
                    Toast.makeText(this, if (ok) "Enviado 💌" else "No se pudo enviar. Revisa tu internet.", Toast.LENGTH_SHORT).show()
                    if (ok) msgIn.setText("")
                }
            }.start()
        })
        famTab.addView(msg)
        famTab.addView(space(12))

        // Historial de alertas
        val hist = card()
        hist.addView(text("🔔 ALERTAS RECIBIDAS", 12f, SUB, bold = true))
        hist.addView(space(6))
        val list = Family.history(this)
        if (list.isEmpty()) {
            hist.addView(text("Sin alertas por ahora 👍", 14f, TEXT))
        } else {
            val fmt = java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.getDefault())
            list.take(30).forEach { m ->
                hist.addView(text(m.title, 14f, TEXT, bold = true).apply { setPadding(0, px(8), 0, 0) })
                hist.addView(text(m.message, 13f, TEXT))
                hist.addView(text(fmt.format(java.util.Date(m.time * 1000)), 11f, SUB))
            }
            hist.addView(space(10))
            hist.addView(ghostButton("Borrar historial") { Family.clearHistory(this); renderFamily() })
        }
        famTab.addView(hist)
        famTab.addView(space(12))
        famTab.addView(ghostButton("Desvincular") {
            Family.unlink(this)
            ParentService.stop(this)
            renderFamily()
        })
    }

    // =====================================================================
    // Pestaña: Recordatorios y alarmas
    // =====================================================================

    private fun buildRemindersTab(): LinearLayout {
        val tab = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(text("Recordatorios\ny alarmas", 22f, TEXT, bold = true),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(chip("+ Nuevo", true) { newReminderDialog() })
        tab.addView(header)
        tab.addView(hint("Tu mascota aparece y te avisa con un globito 🐾"))
        tab.addView(space(14))
        remList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tab.addView(remList)
        return tab
    }

    private fun renderReminders() {
        remList.removeAllViews()
        if (!Reminders.canExact(this)) {
            remList.addView(card().apply {
                addView(text("Para que suenen a la hora exacta, activa \"Alarmas y recordatorios\".", 14f, TEXT))
                addView(space(8))
                addView(ghostButton("Activar") {
                    if (Build.VERSION.SDK_INT >= 31) {
                        startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
                    }
                })
            })
            remList.addView(space(10))
        }
        val list = Reminders.all(this)
        if (list.isEmpty()) {
            remList.addView(card().apply {
                gravity = Gravity.CENTER
                addView(text("⏰", 34f, TEXT).apply { gravity = Gravity.CENTER })
                addView(text("Aún no tienes recordatorios", 16f, TEXT, bold = true).apply { gravity = Gravity.CENTER })
                addView(text("Toca \"+ Nuevo\" para crear el primero", 13f, SUB).apply { gravity = Gravity.CENTER })
            })
            return
        }
        list.forEach { r ->
            val row = card().apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            info.addView(text(r.timeText(), 28f, TEXT, bold = true))
            info.addView(text(r.text, 15f, TEXT))
            info.addView(text(
                (if (r.alarm) "⏰ Alarma" else "🔔 Recordatorio") + " · " +
                    (if (r.daily) "Todos los días" else "Una vez"),
                12f, SUB
            ).apply { setPadding(0, px(4), 0, 0) })
            row.addView(info, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(text("✕", 18f, SUB).apply {
                setPadding(px(14), px(8), px(4), px(8))
                setOnClickListener {
                    Reminders.remove(this@MainActivity, r.id)
                    renderReminders()
                }
            })
            remList.addView(row)
            remList.addView(space(10))
        }
    }

    private fun newReminderDialog() {
        val now = Calendar.getInstance()
        var hour = (now.get(Calendar.HOUR_OF_DAY) + 1) % 24
        var minute = 0
        var alarm = false
        var daily = false

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(8), px(20), px(4))
        }
        val textField = input("¿Qué te recuerdo? Ej: tomar agua")
        box.addView(textField)
        box.addView(space(12))
        val timeBtn = ghostButton("⏰  %02d:%02d".format(hour, minute)) {}
        timeBtn.setOnClickListener {
            TimePickerDialog(this, android.R.style.Theme_Material_Dialog_Alert, { _, h, m ->
                hour = h; minute = m
                timeBtn.text = "⏰  %02d:%02d".format(h, m)
            }, hour, minute, true).show()
        }
        box.addView(timeBtn)
        box.addView(label("Tipo"))
        box.addView(segmented(listOf("Recordatorio", "Alarma")) { alarm = it == 1 })
        box.addView(label("Repetir"))
        box.addView(segmented(listOf("Una vez", "Todos los días")) { daily = it == 1 })

        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Nuevo recordatorio")
            .setView(box)
            .setPositiveButton("Guardar") { _, _ ->
                val t = textField.text.toString().trim()
                if (t.isEmpty()) {
                    Toast.makeText(this, "Escribe qué te recuerdo", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val r = Reminders.add(this, t, hour, minute, daily, alarm)
                Toast.makeText(this, "Listo, te aviso a las ${r.timeText()} 🐾", Toast.LENGTH_SHORT).show()
                renderReminders()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun segmented(items: List<String>, initial: Int = 0, onPick: (Int) -> Unit): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val chips = mutableListOf<TextView>()
        items.forEachIndexed { i, label ->
            val c = chip(label, i == initial) {}
            c.setOnClickListener {
                chips.forEachIndexed { j, other -> styleChip(other, j == i) }
                onPick(i)
            }
            chips += c
            row.addView(c, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = px(8) })
        }
        return row
    }

    // =====================================================================
    // Fotos
    // =====================================================================

    private fun pickPhoto(code: Int) {
        val intent = Intent(Intent.ACTION_GET_CONTENT)
            .setType("image/*")
            .addCategory(Intent.CATEGORY_OPENABLE)
        @Suppress("DEPRECATION")
        startActivityForResult(Intent.createChooser(intent, "Elige una foto"), code)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        when (requestCode) {
            PICK_FACE -> {
                Toast.makeText(this, "Buscando la cara...", Toast.LENGTH_SHORT).show()
                FacePhoto.process(this, uri) { ok, faceFound ->
                    if (!ok) {
                        Toast.makeText(this, "No pude abrir esa foto", Toast.LENGTH_LONG).show()
                        return@process
                    }
                    preview.renderer.face = FacePhoto.load(this)
                    Toast.makeText(
                        this,
                        if (faceFound) "¡Listo! Encontré la cara 😄" else "No vi una cara; usé el centro de la foto",
                        Toast.LENGTH_LONG
                    ).show()
                    refresh()
                }
            }
            PICK_BODY -> {
                Toast.makeText(this, "Quitando el fondo...", Toast.LENGTH_SHORT).show()
                BodyPhoto.process(this, uri) { ok, msg ->
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                    if (ok) {
                        preview.renderer.body = BodyPhoto.load(this)
                        refresh()
                    }
                }
            }
        }
    }

    // =====================================================================
    // Activar
    // =====================================================================

    private fun startPet() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Activa \"Mostrar sobre otras apps\" y vuelve", Toast.LENGTH_LONG).show()
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
            return
        }
        // Reinicia el servicio para que tome el personaje nuevo y los permisos recién dados
        stopService(Intent(this, PetService::class.java))
        startForegroundService(Intent(this, PetService::class.java))
        moveTaskToBack(true)
    }

    // =====================================================================
    // Piezas visuales
    // =====================================================================

    private fun text(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun label(s: String) = text(s, 13f, SUB, bold = true).apply {
        setPadding(0, px(16), 0, px(8))
    }

    private fun hint(s: String) = text(s, 13f, SUB).apply { setPadding(0, px(2), 0, 0) }

    private fun input(hintText: String) = EditText(this).apply {
        hint = hintText
        setHintTextColor(Color.parseColor("#6B7090"))
        setTextColor(TEXT)
        textSize = 16f
        setSingleLine()
        background = rounded(CARD, 16)
        setPadding(px(16), px(14), px(16), px(14))
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius * dp
    }

    private fun gradient(radius: Int) = GradientDrawable(
        GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(A1, A2)
    ).apply { cornerRadius = radius * dp }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(CARD, 22)
        setPadding(px(18), px(16), px(18), px(16))
    }

    private fun chip(s: String, selected: Boolean, onClick: () -> Unit) = TextView(this).apply {
        text = s
        textSize = 14f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setPadding(px(16), px(9), px(16), px(9))
        styleChip(this, selected)
        setOnClickListener { onClick() }
    }

    private fun styleChip(tv: TextView, selected: Boolean) {
        tv.background = if (selected) gradient(20) else rounded(CHIP, 20)
        tv.setTextColor(if (selected) TEXT else Color.parseColor("#C9CDE0"))
    }

    private fun primaryButton(s: String, onClick: () -> Unit) = text(s, 17f, TEXT, bold = true).apply {
        gravity = Gravity.CENTER
        background = gradient(30)
        setPadding(0, px(17), 0, px(17))
        elevation = 6 * dp
        setOnClickListener { onClick() }
    }

    private fun ghostButton(s: String, onClick: () -> Unit) = text(s, 14f, TEXT, bold = true).apply {
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            setColor(CARD)
            cornerRadius = 24 * dp
            setStroke(px(1), Color.parseColor("#3A3D52"))
        }
        setPadding(px(12), px(13), px(12), px(13))
        setOnClickListener { onClick() }
    }

    private fun scrollRow(row: View) = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        addView(row)
    }

    private fun space(h: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, px(h))
    }
}
