package io.github.some_example_name;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.badlogic.gdx.utils.Array;

/**
 * NINJA Atención & Reacción (LibGDX) - VERSIÓN MEJORADA
 * - Ventanas de 1s que pueden ser VERDES (buena) u NARANJAS (trampa).
 * - Tapar el sensor en VERDE => +1 punto (una vez por ventana).
 * - Tapar el sensor en NARANJA => Game Over inmediato.
 * - Sin límite de tiempo; el juego termina solo si fallas en una naranja.
 */
public class NinjaGame extends ApplicationAdapter {

    // Mundo virtual (vertical)
    private static final float WORLD_W = 720f;
    private static final float WORLD_H = 1280f;

    // Timings
    private static final float WINDOW_ACTIVE = 1.0f;
    private static final float COOLDOWN_MIN = 0.7f;
    private static final float COOLDOWN_MAX = 1.4f;

    // Probabilidad de que una ventana sea VERDE (resto NARANJA) - Menos naranjas
    private static final float PROB_GREEN = 0.75f;

    // Estados de ventana
    private enum WindowState { BASE, GREEN, ORANGE }

    // Partícula simple
    private static class Particle {
        float x, y, vx, vy, life, maxLife;
        Color color;

        Particle(float x, float y, Color color) {
            this.x = x;
            this.y = y;
            this.color = new Color(color);
            this.vx = MathUtils.random(-200f, 200f);
            this.vy = MathUtils.random(100f, 400f);
            this.maxLife = MathUtils.random(0.5f, 1.2f);
            this.life = maxLife;
        }

        void update(float dt) {
            x += vx * dt;
            y += vy * dt;
            vy -= 600f * dt; // gravedad
            life -= dt;
        }

        boolean isDead() { return life <= 0; }

        float alpha() { return life / maxLife; }
    }

    private final ProximityBridge bridge;

    public NinjaGame(ProximityBridge bridge) {
        this.bridge = bridge;
    }

    // Render
    private SpriteBatch batch;
    private ShapeRenderer shapes;
    private BitmapFont font;
    private BitmapFont fontSmall;
    private BitmapFont fontLarge;
    private OrthographicCamera cam;
    private Viewport viewport;

    // Juego
    private boolean running = false;
    private boolean gameOver = false;

    private WindowState state = WindowState.BASE;
    private float activeTimer = 0f;
    private float cooldownTimer = 0f;
    private boolean scoredThisWindow = false;

    private int score = 0;
    private int combo = 0;
    private int bestScore = 0;

    // Sensor edge
    private boolean prevCovered = false;

    // Anim/posición
    private float t = 0f;
    private float cx, cy, radius;

    // Efectos visuales
    private Array<Particle> particles = new Array<>();
    private float successFlash = 0f;
    private float shakeAmount = 0f;
    private float targetScale = 1f;
    private float currentScale = 1f;

    // ---- Dificultad dinámica ----
    private float baseProbGreen = 0.75f; // prob. inicial de verde
    private float baseCdMin = 0.7f;
    private float baseCdMax = 1.4f;

    // ---- Sonidos ----
    private Sound sSpawnGreen, sSpawnOrange, sFail;
    private Music mBg;

    // (Opcional) volúmenes centraliados
    private float volSfx = 1.0f;  // efectos
    private float volBg  = 0.6f;  // música


    @Override
    public void create() {
        batch = new SpriteBatch();
        shapes = new ShapeRenderer();

        // Cargar FX
        sSpawnGreen  = safeLoadSound("s/green.mp3");   // puedes usar .mp3 si prefieres
        sSpawnOrange = safeLoadSound("s/orange.mp3");
        sFail        = safeLoadSound("s/fail.mp3");

        // Cargar música
        mBg = safeLoadMusic("s/mBg.mp3");               // o "s/bg.ogg"
        if (mBg != null) {
            mBg.setLooping(true);
            mBg.setVolume(volBg);
        }


        font = new BitmapFont();
        font.getData().setScale(2f);

        fontSmall = new BitmapFont();
        fontSmall.getData().setScale(1.5f);

        fontLarge = new BitmapFont();
        fontLarge.getData().setScale(3f);

        cam = new OrthographicCamera();
        viewport = new com.badlogic.gdx.utils.viewport.ExtendViewport(
            720f, 1280f,   // min world size (vertical)
            900f, 1600f,   // max world size (se “expande” para llenar, sin barras)
            cam
        );
        viewport.apply(true);
        cam.position.set(WORLD_W/2f, WORLD_H/2f, 0);
        cam.update();

        cx = WORLD_W/2f;
        cy = WORLD_H*0.55f;
        radius = 180f;



        resetToWelcome();
    }

    private void resetToWelcome() {
        running = false;
        gameOver = false;
        state = WindowState.BASE;
        activeTimer = 0f;
        cooldownTimer = 0f;
        scoredThisWindow = false;
        score = 0;
        combo = 0;
        prevCovered = false;
        t = 0f;
        particles.clear();
        successFlash = 0f;
        shakeAmount = 0f;
        targetScale = 1f;
        currentScale = 1f;
        stopBg(); // asegúrate de que no siga sonando si vuelves a la pantalla inicial

    }

    private void startGame() {
        running = true;
        gameOver = false;
        state = WindowState.BASE;
        score = 0;
        combo = 0;
        scoredThisWindow = false;
        activeTimer = 0f;
        cooldownTimer = 0.6f;
        particles.clear();
        successFlash = 0f;
        shakeAmount = 0f;
        startBg();

    }
    private Sound safeLoadSound(String path){
        try { return Gdx.audio.newSound(Gdx.files.internal(path)); }
        catch (Exception e){ Gdx.app.error("SND", "No se pudo cargar: "+path, e); return null; }
    }

    private Music safeLoadMusic(String path){
        try { return Gdx.audio.newMusic(Gdx.files.internal(path)); }
        catch (Exception e){ Gdx.app.error("MUS", "No se pudo cargar: "+path, e); return null; }
    }

    private void playSpawnGreen(){ if (sSpawnGreen != null) sSpawnGreen.play(volSfx); }
    private void playSpawnOrange(){ if (sSpawnOrange != null) sSpawnOrange.play(volSfx); }
    private void playFail(){ if (sFail != null) sFail.play(volSfx); }

    private void startBg(){
        if (mBg != null && !mBg.isPlaying()) mBg.play();
    }

    private void stopBg(){
        if (mBg != null && mBg.isPlaying()) mBg.stop();
    }

    @Override
    public void render() {
        float dt = Gdx.graphics.getDeltaTime();
        t += dt;

        // Tap para empezar o reiniciar
        if (Gdx.input.justTouched()) {
            if (!running) startGame();
            else if (gameOver) resetToWelcome();
        }

        // Lógica principal
        if (running && !gameOver) {
            updateState(dt);
            checkSensorEdges();
        }

        // Actualizar efectos
        updateEffects(dt);

        // Pintar
        Gdx.gl.glClearColor(0.05f, 0.05f, 0.08f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);

        // Aplicar shake
        float shakeX = shakeAmount > 0 ? MathUtils.random(-shakeAmount, shakeAmount) : 0;
        float shakeY = shakeAmount > 0 ? MathUtils.random(-shakeAmount, shakeAmount) : 0;
        cam.position.set(WORLD_W/2f + shakeX, WORLD_H/2f + shakeY, 0);
        cam.update();

        shapes.setProjectionMatrix(cam.combined);
        batch.setProjectionMatrix(cam.combined);

        drawBackground();
        drawTarget();
        drawParticles();
        drawHUD();
        drawMessages();

        // Flash de éxito
        if (successFlash > 0) {
            Gdx.gl.glEnable(GL20.GL_BLEND);
            shapes.begin(ShapeRenderer.ShapeType.Filled);
            shapes.setColor(1f, 1f, 1f, successFlash * 0.3f);
            shapes.rect(0, 0, WORLD_W, WORLD_H);
            shapes.end();
        }
    }

    private void updateEffects(float dt) {
        // Actualizar partículas
        for (int i = particles.size - 1; i >= 0; i--) {
            Particle p = particles.get(i);
            p.update(dt);
            if (p.isDead()) particles.removeIndex(i);
        }

        // Fade del flash
        if (successFlash > 0) {
            successFlash -= dt * 3f;
            if (successFlash < 0) successFlash = 0;
        }

        // Fade del shake
        if (shakeAmount > 0) {
            shakeAmount -= dt * 40f;
            if (shakeAmount < 0) shakeAmount = 0;
        }

        // Suavizar escala del objetivo
        currentScale = MathUtils.lerp(currentScale, targetScale, dt * 8f);
    }

    private void updateState(float dt) {
        switch (state) {
            case BASE:
                cooldownTimer -= dt;
                targetScale = 1f;
                if (cooldownTimer <= 0f) {
                    // ---- Rampa de dificultad ----
                    // Aumenta dificultad con score y un poquito con combo
                    float hard = MathUtils.clamp(score * 0.015f + combo * 0.02f, 0f, 0.35f);
                    float probGreen = MathUtils.clamp(baseProbGreen - hard, 0.25f, 0.85f); // límites sanos

                    boolean green = MathUtils.random() < probGreen;
                    state = green ? WindowState.GREEN : WindowState.ORANGE;

                    activeTimer = WINDOW_ACTIVE;
                    scoredThisWindow = false;
                    targetScale = 1.2f;

                    // (Opcional) soniditos al aparecer ventana (ver sección B)
                    if (green) playSpawnGreen();
                    else       playSpawnOrange();
                }
                break;

            case GREEN:
            case ORANGE:
                activeTimer -= dt;
                if (activeTimer <= 0f) {
                    state = WindowState.BASE;

                    // ---- Rampa de enfriamiento ----
                    float prog = MathUtils.clamp(score * 0.02f, 0f, 1f);
                    float cdMin = MathUtils.lerp(baseCdMin, 0.50f, prog);
                    float cdMax = MathUtils.lerp(baseCdMax, 0.80f, prog);
                    cooldownTimer = MathUtils.random(cdMin, cdMax);
                }
                break;
        }
    }

    private void checkSensorEdges() {
        boolean coveredNow = bridge != null && bridge.isCovered();

        if (!prevCovered && coveredNow) {
            if (state == WindowState.GREEN && !scoredThisWindow) {
                score++;
                combo++;
                scoredThisWindow = true;

                // Efectos de éxito
                successFlash = 1f;
                targetScale = 0.8f;
                spawnParticles(cx, cy, Color.valueOf("#00E676"), 15);

                if (bridge != null) bridge.vibrate(35);
            } else if (state == WindowState.ORANGE) {
                gameOver = true;
                running = false;

                if (score > bestScore) bestScore = score;

                // Efectos de fallo
                shakeAmount = 15f;
                spawnParticles(cx, cy, Color.valueOf("#FF5252"), 25);


                playFail();
                if (bridge != null) bridge.vibrate(100);
                stopBg();
            }
        }
        prevCovered = coveredNow;
    }

    private void spawnParticles(float x, float y, Color color, int count) {
        for (int i = 0; i < count; i++) {
            particles.add(new Particle(x, y, color));
        }
    }

    private void drawBackground() {
        shapes.begin(ShapeRenderer.ShapeType.Filled);

        // Gradiente de fondo (simulado con rectángulos)
        int steps = 20;
        float h = WORLD_H / steps;
        for (int i = 0; i < steps; i++) {
            float ratio = (float) i / steps;
            float r = MathUtils.lerp(0.05f, 0.08f, ratio);
            float g = MathUtils.lerp(0.05f, 0.10f, ratio);
            float b = MathUtils.lerp(0.08f, 0.15f, ratio);
            shapes.setColor(r, g, b, 1f);
            shapes.rect(0, i * h, WORLD_W, h);
        }

        // Panel central con sombra suave
        float panelY = WORLD_H * 0.26f;
        float panelH = WORLD_H * 0.62f;

        // Sombra
        shapes.setColor(0f, 0f, 0f, 0.3f);
        shapes.rect(46, panelY - 6, WORLD_W - 92, panelH);

        // Panel
        shapes.setColor(0.10f, 0.10f, 0.14f, 1f);
        shapes.rect(40, panelY, WORLD_W - 80, panelH);

        // Borde brillante superior
        shapes.setColor(0.2f, 0.2f, 0.3f, 0.5f);
        shapes.rect(40, panelY + panelH - 2, WORLD_W - 80, 2);

        shapes.end();
    }

    private void drawTarget() {
        float pulse = 1f;
        float glow = 0f;

        if ((state == WindowState.GREEN && !scoredThisWindow) || state == WindowState.ORANGE) {
            float s = MathUtils.sin(t * 6.0f);
            pulse = 1f + s * 0.08f;
            glow = (s + 1f) * 0.5f;
        }

        float finalRadius = radius * currentScale;

        shapes.begin(ShapeRenderer.ShapeType.Filled);

        // Auras externas (según estado)
        if (state == WindowState.GREEN && !scoredThisWindow) {
            shapes.setColor(0.2f, 0.85f, 0.35f, 0.15f * glow);
            shapes.circle(cx, cy, finalRadius * 1.8f * pulse, 64);
            shapes.setColor(0.2f, 0.85f, 0.35f, 0.1f * glow);
            shapes.circle(cx, cy, finalRadius * 2.2f * pulse, 64);
        } else if (state == WindowState.ORANGE) {
            shapes.setColor(1f, 0.35f, 0f, 0.2f * glow);
            shapes.circle(cx, cy, finalRadius * 1.8f * pulse, 64);
            shapes.setColor(1f, 0.35f, 0f, 0.12f * glow);
            shapes.circle(cx, cy, finalRadius * 2.2f * pulse, 64);
        }

        // Anillos decorativos base
        shapes.setColor(1f, 1f, 1f, 0.08f);
        shapes.circle(cx, cy, finalRadius * 1.4f, 64);
        shapes.setColor(1f, 1f, 1f, 0.05f);
        shapes.circle(cx, cy, finalRadius * 1.7f, 64);

        // Círculo base con gradiente (simulado)
        int layers = 8;
        for (int i = layers; i >= 0; i--) {
            float ratio = (float) i / layers;
            float r = finalRadius * ratio;
            float brightness = 0.5f + ratio * 0.2f;
            shapes.setColor(brightness, brightness * 1.03f, brightness * 1.2f, 1f);
            shapes.circle(cx, cy, r * pulse, 64);
        }

        // Capa de estado (VERDE/NARANJA)
        if (state == WindowState.GREEN) {
            float a = 0.85f * (scoredThisWindow ? 0.5f : 1f);
            // Gradiente verde
            for (int i = 4; i >= 0; i--) {
                float ratio = (float) i / 4;
                float r = finalRadius * ratio * pulse;
                float brightness = 0.3f + ratio * 0.6f;
                shapes.setColor(0.1f + brightness * 0.1f, 0.7f + brightness * 0.15f, 0.2f + brightness * 0.15f, a);
                shapes.circle(cx, cy, r, 64);
            }
        } else if (state == WindowState.ORANGE) {
            // Gradiente naranja
            for (int i = 4; i >= 0; i--) {
                float ratio = (float) i / 4;
                float r = finalRadius * ratio * pulse;
                float brightness = 0.5f + ratio * 0.5f;
                shapes.setColor(brightness, brightness * 0.5f, 0f, 0.9f);
                shapes.circle(cx, cy, r, 64);
            }
        }

        // Borde brillante
        shapes.end();
        shapes.begin(ShapeRenderer.ShapeType.Line);
        Gdx.gl.glLineWidth(3f);
        shapes.setColor(1f, 1f, 1f, 0.6f);
        shapes.circle(cx, cy, finalRadius * pulse, 64);
        Gdx.gl.glLineWidth(1f);
        shapes.end();

        // Punto central
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(1f, 1f, 1f, 0.3f);
        shapes.circle(cx, cy, 10f, 32);
        shapes.end();
    }

    private void drawParticles() {
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (Particle p : particles) {
            p.color.a = p.alpha();
            shapes.setColor(p.color);
            shapes.circle(p.x, p.y, 8f, 16);
        }
        shapes.end();
    }

    private void drawHUD() {
        batch.begin();

        // Panel superior con estadísticas
        shapes.setProjectionMatrix(cam.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(0.08f, 0.08f, 0.12f, 0.85f);
        shapes.rect(20, WORLD_H - 200, WORLD_W - 40, 160);
        shapes.end();

        // Título con sombra
        fontLarge.setColor(0f, 0f, 0f, 0.5f);
        fontLarge.draw(batch, "NINJA", 43, WORLD_H - 45);
        fontLarge.setColor(Color.valueOf("#64B5F6"));
        fontLarge.draw(batch, "NINJA", 40, WORLD_H - 42);

        // Subtítulo
        fontSmall.setColor(Color.valueOf("#90CAF9"));
        fontSmall.draw(batch, "Atención & Reacción", 40, WORLD_H - 90);

        // Puntos con icono
        font.setColor(Color.valueOf("#81C784"));
        font.draw(batch, "🏆 " + score, 40, WORLD_H - 135);

        // Best score
        if (bestScore > 0) {
            fontSmall.setColor(Color.valueOf("#FFD54F"));
            fontSmall.draw(batch, "⭐ Mejor: " + bestScore, WORLD_W - 180, WORLD_H - 135);
        }

        // Combo animado
        if (combo > 1) {
            float scale = 2.5f + MathUtils.sin(t * 8f) * 0.3f;
            float comboAlpha = 0.7f + MathUtils.sin(t * 6f) * 0.3f;

            fontLarge.getData().setScale(scale);
            fontLarge.setColor(1f, 0.4f, 0f, comboAlpha);

            String comboText = "🔥 x" + combo;
            float comboW = approxTextWidth(comboText) * scale / 3f;
            fontLarge.draw(batch, comboText, WORLD_W/2f - comboW/2f, WORLD_H * 0.88f);

            fontLarge.getData().setScale(3f);
        }

        batch.end();
    }

    private void drawMessages() {
        batch.begin();
        if (!running && !gameOver) {
            // Pantalla de bienvenida mejorada
            fontLarge.setColor(Color.WHITE);
            String title = "TOCA PARA JUGAR";
            drawCenteredLarge(title, WORLD_H * 0.65f);

            font.setColor(Color.valueOf("#A5D6A7"));
            String green = "🟢 VERDE: Cubre el sensor";
            drawCentered(green, WORLD_H * 0.52f);

            font.setColor(Color.valueOf("#FFAB91"));
            String orange = "🟠 NARANJA: ¡No toques!";
            drawCentered(orange, WORLD_H * 0.47f);

            fontSmall.setColor(Color.valueOf("#B0BEC5"));
            String info = (bridge != null && bridge.hasProximity())
                ? "Consigue la mayor puntuación posible"
                : "⚠️ Sin sensor de proximidad";
            drawCenteredSmall(info, WORLD_H * 0.38f);

        } else if (gameOver) {
            // Pantalla de game over mejorada
            fontLarge.setColor(Color.valueOf("#EF5350"));
            drawCenteredLarge("GAME OVER", WORLD_H * 0.68f);

            font.setColor(Color.WHITE);
            String scoreText = "Puntos: " + score;
            drawCentered(scoreText, WORLD_H * 0.58f);

            if (score == bestScore && score > 0) {
                fontSmall.setColor(Color.valueOf("#FFD54F"));
                drawCenteredSmall("🎉 ¡NUEVO RÉCORD! 🎉", WORLD_H * 0.52f);
            }

            fontSmall.setColor(Color.valueOf("#90CAF9"));
            drawCenteredSmall("Toca para reiniciar", WORLD_H * 0.44f);

        } else {
            // Estado del juego
            String st;
            Color c;
            float statusY = cy - radius - 50;

            if (state == WindowState.GREEN && !scoredThisWindow) {
                st = "✅ ¡CUBRE AHORA!";
                c = Color.valueOf("#66BB6A");

                // Barra de tiempo
                drawProgressBar(activeTimer / WINDOW_ACTIVE, c);
            } else if (state == WindowState.ORANGE) {
                st = "⚠️ ¡NO TOQUES!";
                c = Color.valueOf("#FF7043");

                // Barra de tiempo
                drawProgressBar(activeTimer / WINDOW_ACTIVE, c);
            } else {
                st = "⏳ Espera...";
                c = Color.valueOf("#64B5F6");
            }

            font.setColor(c);
            drawCentered(st, statusY);
        }
        batch.end();
    }

    private void drawProgressBar(float progress, Color color) {
        float barW = 300f;
        float barH = 8f;
        float barX = WORLD_W/2f - barW/2f;
        float barY = cy - radius - 90;

        shapes.setProjectionMatrix(cam.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);

        // Fondo
        shapes.setColor(0.2f, 0.2f, 0.2f, 0.8f);
        shapes.rect(barX, barY, barW, barH);

        // Progreso
        shapes.setColor(color.r, color.g, color.b, 0.9f);
        shapes.rect(barX, barY, barW * progress, barH);

        // Brillo
        shapes.setColor(1f, 1f, 1f, 0.3f);
        shapes.rect(barX, barY + barH - 2, barW * progress, 2);

        shapes.end();
    }

    private void drawCentered(String s, float y) {
        float w = approxTextWidth(s);
        font.draw(batch, s, WORLD_W/2f - w/2f, y);
    }

    private void drawCenteredSmall(String s, float y) {
        float w = approxTextWidth(s) * 0.75f;
        fontSmall.draw(batch, s, WORLD_W/2f - w/2f, y);
    }

    private void drawCenteredLarge(String s, float y) {
        float w = approxTextWidth(s) * 1.5f;
        fontLarge.draw(batch, s, WORLD_W/2f - w/2f, y);
    }

    private float approxTextWidth(String s) {
        return font.getRegion().getRegionWidth() * s.length() * 0.02f;
    }

    @Override
    public void resize(int width, int height) {
        viewport.update(width, height, true);
    }

    @Override
    public void dispose() {
        batch.dispose();
        shapes.dispose();
        font.dispose();
        fontSmall.dispose();
        fontLarge.dispose();
        if (sSpawnGreen  != null) sSpawnGreen.dispose();
        if (sSpawnOrange != null) sSpawnOrange.dispose();
        if (sFail        != null) sFail.dispose();
        if (mBg          != null) mBg.dispose();

    }
}
