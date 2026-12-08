import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.CountDownLatch;

public class SalaJuego implements Runnable {
    private static int contador = 1;
    private final int idSala;

    private static final int MAX_JUGADORES = 2;
    private static final int TOTAL_RONDAS = 3;
    private static final long DURACION_RONDA_MS = 45000;

    private final Servidor servidor;
    private final List<AtenderCliente> jugadores;
    private final Map<String, Integer> puntuaciones;

    private volatile boolean enCurso = false;
    private volatile boolean partidaTerminada = false;

    // Estado de la ronda actual
    private Reto retoActual;
    private volatile boolean rondaActiva = false;
    private CountDownLatch cerrojoRonda;
    private Timer temporizadorRonda;

    private String ganadorExacto;
    private String expresionGanadora;

    private static class Intento {
        final int valor;
        final int diferencia;
        final String expresion;
        final long instante;

        Intento(int valor, int diferencia, String expresion, long instante) {
            this.valor = valor;
            this.diferencia = diferencia;
            this.expresion = expresion;
            this.instante = instante;
        }
    }

    private final Map<String, Intento> mejoresIntentosRonda;

    public SalaJuego(Servidor servidor) {
        this.servidor = servidor;
        this.jugadores = new ArrayList<>();
        this.puntuaciones = new HashMap<>();
        this.mejoresIntentosRonda = new HashMap<>();
        this.idSala = SalaJuego.siguienteContador();
    }

    public synchronized boolean anadirJugador(AtenderCliente jugador) {
        if (this.estaLlena() || this.enCurso) {
            return false;
        }

        this.jugadores.add(jugador);
        this.puntuaciones.put(jugador.getNombreUsuario(), 0);
        jugador.setSala(this);

        if (this.estaLlena() && !this.enCurso) {
            this.enCurso = true;
            this.servidor.ejecutarTarea(this);
        }
        return true;
    }

    @Override
    public void run() {
        this.difundirMensaje("\n==========================================");
        this.difundirMensaje("  ¡COMIENZA LA PARTIDA DE CIFRAS EXPRÉS!");
        this.difundirMensaje("  Rondas: " + TOTAL_RONDAS + " | Tiempo/ronda: " + (DURACION_RONDA_MS / 1000) + "s");
        this.difundirMensaje("  Reglas: usa +, -, *, / y () con los números dados (máx. 1 vez cada uno).");
        this.difundirMensaje("  Exacto = 10 pts | Mejor aproximación = 5 pts");
        this.difundirMensaje("==========================================\n");

        try {
            for (int ronda = 1; ronda <= TOTAL_RONDAS && !this.partidaTerminada; ronda++) {
                jugarRonda(ronda);

                if (ronda < TOTAL_RONDAS && !this.partidaTerminada) {
                    this.difundirMensaje("Siguiente ronda en 4 segundos...\n");
                    Thread.sleep(4000);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        if (!this.partidaTerminada) {
            anunciarGanadorFinal();
        }

        this.desconectarTodos();
        this.servidor.salaFinalizada(this);
    }

    private void jugarRonda(int numeroRonda) throws InterruptedException {
        final CountDownLatch cerrojo = new CountDownLatch(1);
        final Timer temporizador = new Timer();

        synchronized (this) {
            if (this.jugadores.isEmpty()) {
                this.partidaTerminada = true;
                return;
            }
            this.retoActual = this.servidor.obtenerRetoRonda(numeroRonda - 1);
            this.mejoresIntentosRonda.clear();
            this.ganadorExacto = null;
            this.expresionGanadora = null;
            this.cerrojoRonda = cerrojo;
            this.temporizadorRonda = temporizador;
            this.rondaActiva = true;
        }

        this.difundirMensaje("--- RONDA " + numeroRonda + " de " + TOTAL_RONDAS + " ---");
        this.difundirMensaje(this.retoActual.toString());
        this.difundirMensaje("Escribe tu operación matemática (ej: (50 - 7) * 10 + 2):");

        temporizador.schedule(new TimerTask() {
            @Override
            public void run() {
                alAgotarTiempo(cerrojo);
            }
        }, DURACION_RONDA_MS);

        cerrojo.await();
        temporizador.cancel();

        synchronized (this) {
            if (this.partidaTerminada) {
                return;
            }

            if (this.ganadorExacto != null) {
                int nuevaPuntuacion = this.puntuaciones.getOrDefault(this.ganadorExacto, 0) + 10;
                this.puntuaciones.put(this.ganadorExacto, nuevaPuntuacion);
                this.difundirMensaje("\n🎯 ¡EXACTO! " + this.ganadorExacto + " consigue " +
                        this.retoActual.getObjetivo() + " con [" + this.expresionGanadora + "] (+10 pts).");
            } else {
                this.difundirMensaje("\n⏰ ¡TIEMPO AGOTADO! Nadie alcanzó el número exacto (" + this.retoActual.getObjetivo() + ").");
                resolverMejorAproximacion();
            }

            this.difundirMensaje(formatearMarcador());
        }
    }

    private synchronized void alAgotarTiempo(CountDownLatch cerrojo) {
        if (this.rondaActiva && this.cerrojoRonda == cerrojo) {
            this.rondaActiva = false;
            cerrojo.countDown();
        }
    }

    private void resolverMejorAproximacion() {
        String mejorUsuario = null;
        Intento mejorIntento = null;

        for (Map.Entry<String, Intento> entrada : this.mejoresIntentosRonda.entrySet()) {
            Intento actual = entrada.getValue();
            if (mejorIntento == null ||
                    actual.diferencia < mejorIntento.diferencia ||
                    (actual.diferencia == mejorIntento.diferencia && actual.instante < mejorIntento.instante)) {
                mejorIntento = actual;
                mejorUsuario = entrada.getKey();
            }
        }

        if (mejorUsuario != null && mejorIntento != null) {
            int nuevaPuntuacion = this.puntuaciones.getOrDefault(mejorUsuario, 0) + 5;
            this.puntuaciones.put(mejorUsuario, nuevaPuntuacion);
            this.difundirMensaje("🏅 Mejor aproximación: " + mejorUsuario + " con [" + mejorIntento.expresion +
                    " = " + mejorIntento.valor + "] (diferencia: " + mejorIntento.diferencia + ") (+5 pts).");
        } else {
            this.difundirMensaje("Nadie envió una operación válida en esta ronda (0 pts).");
        }
    }

    public synchronized void enviarExpresion(AtenderCliente jugador, String expresion) {
        if (this.partidaTerminada) {
            return;
        }

        if (!this.rondaActiva) {
            jugador.enviarMensaje("Espera a que comience la ronda para enviar operaciones.");
            return;
        }

        try {
            int valor = EvaluadorExpresion.evaluar(expresion, this.retoActual.getNumeros());
            int objetivo = this.retoActual.getObjetivo();
            int diferencia = Math.abs(objetivo - valor);

            if (diferencia == 0) {
                this.rondaActiva = false;
                this.ganadorExacto = jugador.getNombreUsuario();
                this.expresionGanadora = expresion;
                if (this.temporizadorRonda != null) {
                    this.temporizadorRonda.cancel();
                }
                if (this.cerrojoRonda != null) {
                    this.cerrojoRonda.countDown();
                }
            } else {
                String usuario = jugador.getNombreUsuario();
                Intento anterior = this.mejoresIntentosRonda.get(usuario);
                if (anterior == null || diferencia < anterior.diferencia) {
                    this.mejoresIntentosRonda.put(usuario, new Intento(valor, diferencia, expresion, System.nanoTime()));
                    jugador.enviarMensaje("✔️ Operación válida: " + expresion + " = " + valor +
                            " (a " + diferencia + " del objetivo " + objetivo + "). ¡Aproximación guardada!");
                } else {
                    jugador.enviarMensaje("ℹ️ Operación válida: " + expresion + " = " + valor +
                            " (diferencia: " + diferencia + "). Tu mejor marca sigue siendo " +
                            anterior.valor + " (diferencia: " + anterior.diferencia + ").");
                }
            }

        } catch (IllegalArgumentException e) {
            jugador.enviarMensaje("❌ Operación no válida: " + e.getMessage());
        }
    }

    private synchronized void anunciarGanadorFinal() {
        this.difundirMensaje("\n==========================================");
        this.difundirMensaje("           FIN DE LA PARTIDA");
        this.difundirMensaje(formatearMarcador());

        String ganador = null;
        int maxPuntos = -1;
        boolean empate = false;

        for (Map.Entry<String, Integer> entrada : this.puntuaciones.entrySet()) {
            if (entrada.getValue() > maxPuntos) {
                maxPuntos = entrada.getValue();
                ganador = entrada.getKey();
                empate = false;
            } else if (entrada.getValue() == maxPuntos) {
                empate = true;
            }
        }

        if (ganador != null && !empate && maxPuntos > 0) {
            this.difundirMensaje("🏆 ¡CAMPEÓN DE LA SALA: " + ganador + " con " + maxPuntos + " puntos!");
            this.servidor.registrarVictoria(ganador);
        } else {
            this.difundirMensaje("🤝 ¡La partida ha terminado en empate!");
        }
        this.difundirMensaje("==========================================\n");
    }

    private String formatearMarcador() {
        StringBuilder sb = new StringBuilder("📊 Marcador: ");
        for (Map.Entry<String, Integer> entrada : this.puntuaciones.entrySet()) {
            sb.append(entrada.getKey()).append(" = ").append(entrada.getValue()).append(" pts | ");
        }
        return sb.toString();
    }

    private synchronized void difundirMensaje(String mensaje) {
        for (AtenderCliente jugador : this.jugadores) {
            jugador.enviarMensaje(mensaje);
        }
    }

    public boolean estaEnCurso() {
        return this.enCurso;
    }

    public boolean estaLlena() {
        return this.jugadores.size() >= SalaJuego.MAX_JUGADORES;
    }

    public int getIdSala() {
        return this.idSala;
    }

    public synchronized int getNumJugadores() {
        return this.jugadores.size();
    }

    public int getMaxJugadores() {
        return SalaJuego.MAX_JUGADORES;
    }

    private static synchronized int siguienteContador() {
        return SalaJuego.contador++;
    }

    public synchronized void desconectarTodos() {
        List<AtenderCliente> copia = new ArrayList<>(this.jugadores);
        this.jugadores.clear();
        for (AtenderCliente jugador : copia) {
            jugador.desconectar();
        }
    }

    public synchronized void eliminarJugador(AtenderCliente jugador) {
        if (!this.jugadores.remove(jugador)) {
            return;
        }

        this.difundirMensaje("⚠️ " + jugador.getNombreUsuario() + " ha abandonado la sala.");

        if (this.jugadores.size() < 2 && this.enCurso && !this.partidaTerminada) {
            this.partidaTerminada = true;
            this.rondaActiva = false;
            if (this.temporizadorRonda != null) {
                this.temporizadorRonda.cancel();
            }
            if (this.cerrojoRonda != null) {
                this.cerrojoRonda.countDown();
            }
        }
    }
}