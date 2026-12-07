import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.util.Scanner;

public class Cliente {

    public static void main(String[] args) {
        String host = "localhost";
        int puerto = 5000;

        try (Socket socket = new Socket(host, puerto);
             DataInputStream entrada = new DataInputStream(socket.getInputStream());
             DataOutputStream salida = new DataOutputStream(socket.getOutputStream());
             Scanner teclado = new Scanner(System.in)) {

            EscuchaCliente escucha = new EscuchaCliente(entrada);
            escucha.start();

            boolean ejecutando = true;

            while (ejecutando) {
                if (teclado.hasNextLine()) {
                    String linea = teclado.nextLine();
                    if (linea.trim().isEmpty()) {
                        continue;
                    }
                    enviarMensaje(linea, salida);

                    if ("QUIT".equalsIgnoreCase(linea.trim())) {
                        ejecutando = false;
                        escucha.detener();
                    }
                }
            }

        } catch (IOException e) {
            System.out.println("No se pudo conectar al servidor o error de entrada/salida.");
        }
    }

    private static void enviarMensaje(String mensaje, DataOutputStream salida) {
        try {
            byte[] datos = mensaje.getBytes("UTF-8");
            salida.writeInt(datos.length);
            salida.write(datos);
            salida.flush();
        } catch (IOException e) {
            System.out.println("Error al enviar el mensaje.");
        }
    }
}