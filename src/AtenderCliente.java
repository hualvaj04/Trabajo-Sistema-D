import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;

public class AtenderCliente implements Runnable {
    private final Servidor servidor;
    private final Socket socket;
    private DataInputStream entrada;
    private DataOutputStream salida;

    private SalaJuego sala;
    private String nombreUsuario;
    private volatile boolean ejecutando;

    public AtenderCliente(Socket socket, Servidor servidor) {
        this.socket = socket;
        this.servidor = servidor;
        this.ejecutando = true;

        try {
            this.entrada = new DataInputStream(socket.getInputStream());
            this.salida = new DataOutputStream(socket.getOutputStream());
        } catch (IOException e) {
            this.ejecutando = false;
        }
    }

    public void setSala(SalaJuego sala) {
        this.sala = sala;
    }

    public String getNombreUsuario() {
        return this.nombreUsuario;
    }

    public synchronized void enviarMensaje(String mensaje) {
        try {
            if (!this.ejecutando) {
                return;
            }
            byte[] datos = mensaje.getBytes("UTF-8");
            this.salida.writeInt(datos.length);
            this.salida.write(datos);
            this.salida.flush();
        } catch (IOException e) {
            this.desconectar();
        }
    }

    private String leerMensaje() throws IOException {
        int longitud = this.entrada.readInt();
        if (longitud < 0 || longitud > 4096) {
            throw new IOException("Mensaje demasiado largo o no válido");
        }
        byte[] datos = new byte[longitud];
        this.entrada.readFully(datos);
        return new String(datos, "UTF-8");
    }

    public void desconectar() {
        synchronized (this) {
            if (!this.ejecutando) {
                return;
            }
            this.ejecutando = false;
        }

        if (this.sala != null) {
            this.sala.eliminarJugador(this);
        }
        if (this.servidor != null) {
            this.servidor.eliminarManejadorCliente(this);
            this.servidor.eliminarSesionUsuario(this.nombreUsuario);
        }

        try {
            if (this.entrada != null) this.entrada.close();
            if (this.salida != null) this.salida.close();
            if (this.socket != null) this.socket.close();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    @Override
    public void run() {
        try {
            while (this.ejecutando) {
                this.enviarMensaje("Escribe REGISTER para crear usuario o LOGIN para iniciar sesión (o QUIT para salir): ");
                String opcion = this.leerMensaje().trim().toUpperCase();

                if (opcion.equals("QUIT")) {
                    this.enviarMensaje("Desconectando...");
                    return;
                } else if (opcion.equals("REGISTER")) {
                    this.enviarMensaje("Introduce un nombre de usuario: ");
                    String nuevoUsuario = this.leerMensaje().trim();

                    this.enviarMensaje("Introduce una contraseña: ");
                    String nuevaContrasena = this.leerMensaje().trim();

                    if (nuevoUsuario.isEmpty() || nuevaContrasena.isEmpty()) {
                        this.enviarMensaje("Usuario y contraseña no pueden estar vacíos.");
                    } else if (this.servidor.registrarUsuario(nuevoUsuario, nuevaContrasena)) {
                        this.enviarMensaje("Registro exitoso. Ahora puedes hacer LOGIN.");
                    } else {
                        this.enviarMensaje("El usuario ya existe. Inténtalo de nuevo.");
                    }

                } else if (opcion.equals("LOGIN")) {
                    this.enviarMensaje("Introduce tu usuario: ");
                    String usuario = this.leerMensaje().trim();

                    this.enviarMensaje("Introduce tu contraseña: ");
                    String contrasena = this.leerMensaje().trim();

                    if (this.servidor.autenticarUsuario(usuario, contrasena)) {
                        this.nombreUsuario = usuario;
                        int victorias = this.servidor.obtenerVictoriasUsuario(this.nombreUsuario);
                        this.enviarMensaje("¡Login correcto! Bienvenido, " + this.nombreUsuario + " (Victorias totales: " + victorias + ").");
                        break;
                    } else {
                        this.enviarMensaje("Login fallido: Credenciales incorrectas o usuario ya conectado.");
                    }

                } else {
                    this.enviarMensaje("Opción no válida. Usa REGISTER o LOGIN.");
                }
            }

            this.servidor.asignarJugadorASala(this);

            if (this.sala != null) {
                this.enviarMensaje("Estás en la sala " + this.sala.getIdSala() +
                        " (" + this.sala.getNumJugadores() + "/" + this.sala.getMaxJugadores() + " jugadores). Esperando rival...");
            }

            while (this.ejecutando) {
                String entradaTexto = this.leerMensaje().trim();

                if (entradaTexto.equalsIgnoreCase("QUIT")) {
                    this.enviarMensaje("Desconectando...");
                    break;
                }

                if (this.sala != null) {
                    this.sala.enviarExpresion(this, entradaTexto);
                } else {
                    this.enviarMensaje("Esperando a ser asignado a una sala...");
                }
            }
        } catch (IOException e) {
            System.out.println("El cliente " + (this.nombreUsuario != null ? this.nombreUsuario : "anónimo") + " se ha desconectado.");
        } finally {
            this.desconectar();
        }
    }
}
