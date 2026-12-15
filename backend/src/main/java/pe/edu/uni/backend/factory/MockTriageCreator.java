package pe.edu.uni.backend.factory;

import pe.edu.uni.backend.adapter.GuiaSintomas;
import pe.edu.uni.backend.adapter.ProveedorTriageException;
import pe.edu.uni.backend.adapter.TriageProvider;

/**
 * Proveedor simulado: reconoce el nombre de la especialidad o términos asociados de {@link GuiaSintomas}.
 * Con una frase de caída configurada, simula la indisponibilidad del proveedor para ensayos de fallback.
 */
public class MockTriageCreator extends TriageProviderCreator {
    private final String fraseCaida;

    public MockTriageCreator() {
        this("");
    }

    public MockTriageCreator(String fraseCaida) {
        this.fraseCaida = fraseCaida == null ? "" : GuiaSintomas.normalizar(fraseCaida);
    }

    @Override
    public TriageProvider createProvider() {
        return (mensaje, catalogo) -> {
            if (!fraseCaida.isEmpty() && GuiaSintomas.normalizar(mensaje).contains(fraseCaida)) {
                throw new ProveedorTriageException("simulado_no_disponible");
            }
            return GuiaSintomas.sugerir(mensaje, catalogo);
        };
    }
}
