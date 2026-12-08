package com.mascota.virtual

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

/** Editor del personaje + botones para activar la mascota. */
class MainActivity : Activity() {

    companion object {
        private const val PICK_PHOTO = 42
    }

    private var config = CharacterConfig()
    private lateinit var preview: CharacterPreview
    private lateinit var options: LinearLayout
    private lateinit var nameField: EditText
    private var hasOfficial = false

    private val dp: Float get() = resources.displayMetrics.density
    private val accent = Color.parseColor("#3A6FD8")
    private val textDark = Color.parseColor("#22313F")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        config = CharacterConfig.load(this)
        hasOfficial = PetSprites(this).available
        if (!hasOfficial && config.species == CharacterConfig.OFICIAL) {
            config = config.copy(species = CharacterConfig.PERSONA)
        }

        val pad = (20 * dp).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(Color.WHITE)
        }

        root.addView(TextView(this).apply {
            text = "Crea tu mascota"
            textSize = 26f
            setTextColor(textDark)
            gravity = Gravity.CENTER
        })

        preview = CharacterPreview(this)
        preview.renderer.config = config
        preview.renderer.face = FacePhoto.load(this)
        root.addView(preview, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, (210 * dp).toInt()
        ))

        nameField = EditText(this).apply {
            hint = "Nombre de tu mascota"
            setText(config.name)
            setSingleLine()
        }
        root.addView(nameField)

        // Tamaño (tope: 10% de la pantalla)
        val sizeLabel = label("Tamaño: ${config.size}%")
        root.addView(sizeLabel)
        root.addView(SeekBar(this).apply {
            min = CharacterConfig.SIZE_MIN
            max = CharacterConfig.SIZE_MAX
            progress = config.size.coerceIn(CharacterConfig.SIZE_MIN, CharacterConfig.SIZE_MAX)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, value: Int, fromUser: Boolean) {
                    config = config.copy(size = value)
                    sizeLabel.text = "Tamaño: $value%"
                }
                override fun onStartTrackingTouch(sb: SeekBar) {}
                override fun onStopTrackingTouch(sb: SeekBar) {}
            })
        })

        options = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(options)
        buildOptions()

        root.addView(space(16))
        root.addView(Button(this).apply {
            text = "Guardar y activar"
            setOnClickListener {
                config = config.copy(name = nameField.text.toString().trim().ifEmpty { "Mascota" })
                config.save(this@MainActivity)
                startPet()
            }
        })
        root.addView(Button(this).apply {
            text = "Quitar mascota"
            setOnClickListener { stopService(Intent(this@MainActivity, PetService::class.java)) }
        })
        root.addView(Button(this).apply {
            text = "Permitir que reaccione a mis apps"
            setOnClickListener {
                Toast.makeText(
                    this@MainActivity,
                    "Busca \"Mascota Virtual\" y activa el acceso al uso",
                    Toast.LENGTH_LONG
                ).show()
                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            }
        })

        setContentView(ScrollView(this).apply { addView(root) })
    }

    // ---------- Opciones del editor ----------

    private fun buildOptions() {
        options.removeAllViews()
        val species = if (hasOfficial) CharacterConfig.SPECIES else CharacterConfig.SPECIES.dropLast(1)
        textRow("Tipo", species, config.species) { config.copy(species = it) }

        if (config.species == CharacterConfig.OFICIAL) {
            options.addView(label("Usa el personaje 3D incluido en la app."))
            return
        }
        if (config.species == CharacterConfig.FOTO) {
            options.addView(label("Tu foto (se busca la cara automáticamente)"))
            options.addView(Button(this).apply {
                text = if (preview.renderer.face == null) "Elegir foto" else "Cambiar foto"
                setOnClickListener { pickPhoto() }
            })
            colorRow("Manos", CharacterConfig.SKIN, config.bodyColor) { config.copy(bodyColor = it) }
            colorRow("Ropa", CharacterConfig.OUTFIT, config.outfitColor) { config.copy(outfitColor = it) }
            textRow("Accesorio", listOf("Nada", "Jockey", "Gorro", "Corona"),
                config.accessory, ids = listOf(0, 3, 4, 5)) { config.copy(accessory = it) }
            return
        }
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
            val sel = i == selected
            row.addView(TextView(this).apply {
                text = txt
                textSize = 14f
                setPadding((14 * dp).toInt(), (8 * dp).toInt(), (14 * dp).toInt(), (8 * dp).toInt())
                setTextColor(if (sel) Color.WHITE else textDark)
                background = GradientDrawable().apply {
                    cornerRadius = 20 * dp
                    setColor(if (sel) accent else Color.parseColor("#EEF1F5"))
                }
                setOnClickListener { config = onPick(i); refresh() }
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (8 * dp).toInt() })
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
                    setStroke(((if (sel) 3 else 1) * dp).toInt(), if (sel) accent else Color.parseColor("#CCCCCC"))
                }
                setOnClickListener { config = onPick(i); refresh() }
            }, LinearLayout.LayoutParams((38 * dp).toInt(), (38 * dp).toInt()).apply {
                marginEnd = (10 * dp).toInt()
            })
        }
        options.addView(scrollRow(row))
    }

    private fun scrollRow(row: View) = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        addView(row)
    }

    private fun label(text: String) = TextView(this).apply {
        this.text = text
        textSize = 15f
        setTextColor(Color.parseColor("#5B6C8F"))
        setPadding(0, (14 * dp).toInt(), 0, (6 * dp).toInt())
    }

    private fun space(h: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, (h * dp).toInt())
    }

    // ---------- Foto ----------

    private fun pickPhoto() {
        val intent = Intent(Intent.ACTION_GET_CONTENT)
            .setType("image/*")
            .addCategory(Intent.CATEGORY_OPENABLE)
        @Suppress("DEPRECATION")
        startActivityForResult(Intent.createChooser(intent, "Elige una foto"), PICK_PHOTO)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode != PICK_PHOTO || resultCode != RESULT_OK || uri == null) return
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

    // ---------- Activar ----------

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
}
