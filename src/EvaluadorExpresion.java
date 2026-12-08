import java.util.ArrayList;
import java.util.List;

public class EvaluadorExpresion {
    private final String expresion;
    private int pos;
    private final List<Integer> numerosUsados;

    private EvaluadorExpresion(String expresion) {
        this.expresion = expresion;
        this.pos = 0;
        this.numerosUsados = new ArrayList<>();
    }

    public static int evaluar(String expresion, List<Integer> numerosDisponibles) {
        if (expresion == null || expresion.trim().isEmpty()) {
            throw new IllegalArgumentException("La expresión está vacía.");
        }

        EvaluadorExpresion analizador = new EvaluadorExpresion(expresion);
        int resultado = analizador.analizarExpresion();

        analizador.saltarEspacios();
        if (analizador.pos < analizador.expresion.length()) {
            throw new IllegalArgumentException("Carácter inesperado en la posición " + (analizador.pos + 1) + ".");
        }

        List<Integer> bolsa = new ArrayList<>(numerosDisponibles);
        for (Integer num : analizador.numerosUsados) {
            if (!bolsa.remove(num)) {
                throw new IllegalArgumentException("El número " + num + " no está disponible o lo has usado demasiadas veces.");
            }
        }

        return resultado;
    }

    private void saltarEspacios() {
        while (pos < expresion.length() && Character.isWhitespace(exprAt(pos))) {
            pos++;
        }
    }

    private char exprAt(int indice) {
        return expresion.charAt(indice);
    }

    private int analizarExpresion() {
        int valor = analizarTermino();
        while (true) {
            saltarEspacios();
            if (pos < expresion.length() && exprAt(pos) == '+') {
                pos++;
                valor += analizarTermino();
            } else if (pos < expresion.length() && exprAt(pos) == '-') {
                pos++;
                valor -= analizarTermino();
            } else {
                break;
            }
        }
        return valor;
    }

    private int analizarTermino() {
        int valor = analizarFactor();
        while (true) {
            saltarEspacios();
            if (pos < expresion.length() && exprAt(pos) == '*') {
                pos++;
                valor *= analizarFactor();
            } else if (pos < expresion.length() && exprAt(pos) == '/') {
                pos++;
                int divisor = analizarFactor();
                if (divisor == 0) {
                    throw new IllegalArgumentException("No se puede dividir entre cero.");
                }
                if (valor % divisor != 0) {
                    throw new IllegalArgumentException("División no exacta (" + valor + " / " + divisor + "). Solo se permiten divisiones enteras.");
                }
                valor /= divisor;
            } else {
                break;
            }
        }
        return valor;
    }

    private int analizarFactor() {
        saltarEspacios();
        if (pos >= expresion.length()) {
            throw new IllegalArgumentException("Expresión incompleta al final.");
        }

        char c = exprAt(pos);
        if (c == '(') {
            pos++;
            int valor = analizarExpresion();
            saltarEspacios();
            if (pos >= expresion.length() || exprAt(pos) != ')') {
                throw new IllegalArgumentException("Falta un paréntesis de cierre ')'.");
            }
            pos++;
            return valor;
        }

        if (c == '-') {
            pos++;
            return -analizarFactor();
        }

        if (c == '+') {
            pos++;
            return analizarFactor();
        }

        if (Character.isDigit(c)) {
            int inicio = pos;
            while (pos < expresion.length() && Character.isDigit(exprAt(pos))) {
                pos++;
            }
            int numero = Integer.parseInt(expresion.substring(inicio, pos));
            numerosUsados.add(numero);
            return numero;
        }

        throw new IllegalArgumentException("Símbolo no válido: '" + c + "'.");
    }
}