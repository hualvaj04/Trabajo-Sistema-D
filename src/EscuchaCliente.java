import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;

public class EscuchaCliente extends Thread {
    private final DataInputStream entrada;
    private volatile boolean ejecutando;

    public EscuchaCliente(DataInputStream entrada) {
        this.entrada = entrada;
        this.ejecutando = true;
    }

    @Override
    public void run() {
        try {
            while (this.ejecutando) {
                String mensaje = leerMensaje();
                System.out.println(mensaje);
            }
        } catch (EOFException e) {
            System.out.println("\n--- El servidor ha cerrado la conexión (Partida terminada) ---");
        } catch (IOException e) {
            if (this.ejecutando) {
                System.out.println("Error de conexión: " + e.getMessage());
            }
        } finally {
            if (this.ejecutando) {
                System.out.println("Cerrando aplicación...");
                System.exit(0);
            }
        }
    }

    private String leerMensaje() throws IOException {
        int longitud = this.entrada.readInt();
        if (longitud <= 0 || longitud > 4096) {
            throw new IOException("Longitud de mensaje no permitida");
        }
        byte[] datos = new byte[longitud];
        this.entrada.readFully(datos);
        return new String(datos, "UTF-8");
    }

    public void detener() {
        this.ejecutando = false;
    }
}
