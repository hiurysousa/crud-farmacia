package service;

import dao.ClienteDAO;
import dao.ProdutoDAO;
import dao.ReceitaDAO;
import exception.RegraNegocioException;
import exception.ValidacaoException;
import model.Cliente;
import model.Cosmetico;
import model.Medicamento;
import model.Receita;
import model.enums.CategoriaRegulatoria;
import model.enums.CategoriaUsoCosmetico;
import model.enums.TipoMedicamento;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReceitaServiceTest {

    @Mock
    private ReceitaDAO receitaDAO;

    @Mock
    private ClienteDAO clienteDAO;

    @Mock
    private ProdutoDAO produtoDAO;

    @InjectMocks
    private ReceitaService receitaService;

    private Cliente criarClienteAtivo(Long id) {
        Cliente c = new Cliente("Maria", "52998224725");
        c.setId(id);
        c.setAtivo(true);
        return c;
    }

    private Medicamento criarMedicamentoAtivo(Long id) {
        Medicamento m = new Medicamento("Amoxicilina", "Medley", new BigDecimal("40.00"), "7891111");
        m.setId(id);
        m.setPrincipioAtivo("Amoxicilina");
        m.setDosagem("500mg");
        m.setTipo(TipoMedicamento.ANTIBIOTICO);
        m.setCategoriaRegulatoria(CategoriaRegulatoria.RETENCAO);
        m.setAtivo(true);
        return m;
    }

    @Test
    void deveRegistrarReceitaComSucessoENormalizarCampos() {
        Cliente cliente = criarClienteAtivo(1L);
        Medicamento med = criarMedicamentoAtivo(10L);

        Receita receita = new Receita(cliente, "  REC-001  ", LocalDate.now(), "  Dr. João  ", " crm-ce 12345 ", false);
        receita.adicionarItem(med, 2);

        when(clienteDAO.buscarPorId(1L)).thenReturn(Optional.of(cliente));
        when(produtoDAO.buscarPorId(10L)).thenReturn(Optional.of(med));

        receitaService.registrar(receita);

        assertEquals("REC-001", receita.getNumero());
        assertEquals("Dr. João", receita.getNomeMedico());
        assertEquals("CRM-CE 12345", receita.getCrmMedico());
        verify(receitaDAO).inserir(receita);
    }

    @Test
    void deveFalharAoRegistrarReceitaInvalidaOuJaRetida() {
        Cliente cliente = criarClienteAtivo(1L);
        Medicamento med = criarMedicamentoAtivo(10L);

        Receita jaRetida = new Receita(cliente, "REC-1", LocalDate.now(), "Dr. João", "CE-12345", true);
        jaRetida.adicionarItem(med, 1);
        assertThrows(RegraNegocioException.class, () -> receitaService.registrar(jaRetida));

        Receita dataFutura = new Receita(cliente, "REC-2", LocalDate.now().plusDays(1), "Dr. João", "CE-12345", false);
        dataFutura.adicionarItem(med, 1);
        assertThrows(RegraNegocioException.class, () -> receitaService.registrar(dataFutura));

        Receita crmInvalido = new Receita(cliente, "REC-3", LocalDate.now(), "Dr. João", "12345", false);
        crmInvalido.adicionarItem(med, 1);
        assertThrows(ValidacaoException.class, () -> receitaService.registrar(crmInvalido));

        Receita semItens = new Receita(cliente, "REC-4", LocalDate.now(), "Dr. João", "CE-12345", false);
        assertThrows(RegraNegocioException.class, () -> receitaService.registrar(semItens));

        Receita medDuplicado = new Receita(cliente, "REC-5", LocalDate.now(), "Dr. João", "CE-12345", false);
        medDuplicado.adicionarItem(med, 1);
        medDuplicado.adicionarItem(med, 2);
        assertThrows(RegraNegocioException.class, () -> receitaService.registrar(medDuplicado));

        Cosmetico cosm = new Cosmetico("Creme", "Nivea", new BigDecimal("20.00"), "7892222");
        cosm.setId(99L);
        cosm.setCategoriaUso(CategoriaUsoCosmetico.PELE);
        Receita comCosmetico = new Receita(cliente, "REC-6", LocalDate.now(), "Dr. João", "CE-12345", false);
        comCosmetico.adicionarItem(med, 1);
        when(clienteDAO.buscarPorId(1L)).thenReturn(Optional.of(cliente));
        when(produtoDAO.buscarPorId(10L)).thenReturn(Optional.of(cosm));
        assertThrows(RegraNegocioException.class, () -> receitaService.registrar(comCosmetico));

        cliente.setAtivo(false);
        assertThrows(RegraNegocioException.class, () -> receitaService.registrar(comCosmetico));

        verify(receitaDAO, never()).inserir(any());
    }

    @Test
    void deveAtualizarReceitaNaoRetidaEFalharAoAlterarReceitaRetida() {
        Cliente cliente = criarClienteAtivo(1L);
        Medicamento med = criarMedicamentoAtivo(10L);

        Receita existente = new Receita(cliente, "REC-1", LocalDate.now(), "Dr. João", "CE-12345", false);
        existente.setId(5L);
        existente.adicionarItem(med, 1);

        Receita atualizada = new Receita(cliente, "REC-1B", LocalDate.now(), "Dr. João", "CE-12345", false);
        atualizada.setId(5L);
        atualizada.adicionarItem(med, 3);

        when(receitaDAO.buscarPorId(5L)).thenReturn(Optional.of(existente));
        when(clienteDAO.buscarPorId(1L)).thenReturn(Optional.of(cliente));
        when(produtoDAO.buscarPorId(10L)).thenReturn(Optional.of(med));

        receitaService.atualizar(atualizada);
        verify(receitaDAO).atualizar(atualizada);

        Receita tentativaReterNaAtualizacao = new Receita(cliente, "REC-1B", LocalDate.now(), "Dr. João", "CE-12345", true);
        tentativaReterNaAtualizacao.setId(5L);
        tentativaReterNaAtualizacao.adicionarItem(med, 3);
        assertThrows(RegraNegocioException.class, () -> receitaService.atualizar(tentativaReterNaAtualizacao));

        existente.setRetida(true);
        assertThrows(RegraNegocioException.class, () -> receitaService.atualizar(atualizada));
    }

    @Test
    void deveReterEValidarReceitaParaVenda() {
        Cliente cliente = criarClienteAtivo(1L);
        Medicamento med = criarMedicamentoAtivo(10L);

        Receita receita = new Receita(cliente, "REC-1", LocalDate.now(), "Dr. João", "CE-12345", false);
        receita.setId(5L);
        receita.adicionarItem(med, 2);

        when(receitaDAO.buscarPorId(5L)).thenReturn(Optional.of(receita));

        receitaService.validarParaVenda(5L, 1L);
        assertThrows(RegraNegocioException.class, () -> receitaService.validarParaVenda(5L, null));
        assertThrows(RegraNegocioException.class, () -> receitaService.validarParaVenda(5L, 99L));

        receitaService.reterReceita(5L);
        assertTrue(receita.isRetida());
        verify(receitaDAO).atualizar(receita);

        assertThrows(RegraNegocioException.class, () -> receitaService.reterReceita(5L));
        assertThrows(RegraNegocioException.class, () -> receitaService.validarParaVenda(5L, 1L));
    }

    @Test
    void deveFalharValidarParaVendaQuandoReceitaSemItensOuClienteInativo() {
        Cliente clienteInativo = criarClienteAtivo(1L);
        clienteInativo.setAtivo(false);

        Receita receitaSemItens = new Receita(clienteInativo, "REC-1", LocalDate.now(), "Dr. João", "CE-12345", false);
        receitaSemItens.setId(5L);

        when(receitaDAO.buscarPorId(5L)).thenReturn(Optional.of(receitaSemItens));
        assertThrows(RegraNegocioException.class, () -> receitaService.validarParaVenda(5L, 1L));

        clienteInativo.setAtivo(true);
        assertThrows(RegraNegocioException.class, () -> receitaService.validarParaVenda(5L, 1L));
    }
}
