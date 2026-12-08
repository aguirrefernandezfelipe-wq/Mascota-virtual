# Mascota Virtual (prototipo Android)

## Crea tu personaje
Al abrir la app aparece el editor: elige Persona, Perro, Gato, Conejo u Oso,
y personaliza piel/pelaje, peinado, color de pelo, ropa/collar, ojos y accesorio
(lentes, lentes de sol, jockey, gorro, corona). Ponle nombre y toca "Guardar y activar".
Todo queda guardado en el celular: sin internet ni servidores.

Una mascota que camina sobre la pantalla, encima de cualquier app.
Ocupa aprox. el 1,5 % de la pantalla (máximo pedido: 10 %).

## Qué hace
- Camina sola a puntos al azar y se detiene a descansar.
- Arrástrala con el dedo para moverla.
- Tócala: salta feliz y sale un corazón.
- Si no la tocas por 45 segundos, se duerme (Zzz). Tócala para despertarla.
- Para quitarla: botón "Quitar mascota" en la app o "Guardar mascota" en la notificación.

## Cómo instalarla
1. Instala Android Studio en tu PC (gratis): https://developer.android.com/studio
2. Descomprime esta carpeta y ábrela con File > Open.
3. Si pide crear el "Gradle wrapper" o sincronizar, acepta y espera.
4. En tu celular: Ajustes > Acerca del teléfono > toca 7 veces "Número de compilación"
   para activar Opciones de desarrollador, y luego activa "Depuración USB".
5. Conecta el celular por USB y presiona el botón verde ▶ (Run).
6. En la app, toca "Activar mascota" y permite "Mostrar sobre otras apps".

Para generar un APK para compartir: Build > Build APK(s).

## Personalizar
- Colores: `bodyColor` y `bodyDark` en PetView.kt
- Tamaño: el `0.16f` en PetService.kt (lado = 16 % del ancho)
- Velocidad al caminar: `sizePx * 1.1f` en PetView.kt
- Tiempo hasta dormirse: `idleSinceTouch > 45f` en PetView.kt

## Usar un personaje real animado (tipo figura 3D)
Pon animaciones .webp con fondo transparente en `app/src/main/assets/pet/`:
- `idle1.webp`, `idle2.webp`... (quieto, saludando, hablando, pulgar arriba)
- `walk1.webp` (caminando), `happy1.webp` (al tocarlo), `sleep1.webp` (durmiendo), `drag1.webp` (al arrastrarlo)

Solo `idle` es obligatorio; los demás usan `idle` si faltan.
Si tienes clips con fondo verde liso: `tools/convertir_clip.sh clip.mp4 idle1.webp`
Sin archivos, la app usa la mascota verde dibujada por código.

## Reacciona a tus apps
Toca "Permitir que reaccione a mis apps" y activa el acceso al uso para Mascota Virtual.
Cuando abres WhatsApp, el navegador, Instagram, Facebook, YouTube, Maps, etc.,
la mascota entra caminando desde un borde y dice una frase en un globo.
- Solo ve QUÉ app abriste, nunca lo que escribes o ves. Nada sale del celular.
- Máximo una reacción por app cada 60 segundos.
- Frases y apps: edita Reactions.kt
