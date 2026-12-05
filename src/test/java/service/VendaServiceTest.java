package service;

import dao.ClienteDAO;
import dao.FuncionarioDAO;
import dao.LoteEstoqueDAO;
import dao.ProdutoDAO;
import dao.ReceitaDAO;
import dao.VendaDAO;
import exception.PersistenciaException;
import exception.RegraNegocioException;
import exception.ValidacaoException;
import model.Cliente;
import model.Cosmetico;
import model.Farmaceutico;
import model.Funcionario;
import model.ItemVenda;
import model.LoteEstoque;
import model.Medicamento;
import model.Receita;
import model.Venda;
import model.enums.CargoFuncionario;
import model.enums.CategoriaRegulatoria;
import model.enums.CategoriaUsoCosmetico;
import model.enums.StatusVenda;
import model.enums.TipoMedicamento;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VendaServiceTest {

    @Mock
    private VendaDAO vendaDAO;
    @Mock
    private ProdutoDAO produtoDAO;
    @Mock
    private LoteEstoqueDAO loteDAO;
    @Mock
    private ClienteDAO clienteDAO;
    @Mock
    private FuncionarioDAO funcionarioDAO;
    @Mock
    private ReceitaDAO receitaDAO;

    private VendaService vendaService;

    @BeforeEach
    void setUp() {
        vendaService = new VendaService(vendaDAO, produtoDAO, loteDAO, clienteDAO, funcionarioDAO, receitaDAO);
    }

    private Funcionario criarAtendente(Long id) {
        Funcionario f = new Funcionario("Carlos", "52998224725");
        f.setId(id);
        f.setMatricula("ATD-1");
        f.setCargo(CargoFuncionario.ATENDENTE);
        f.setAtivo(true);
        return f;
    }

    private Farmaceutico criarFarmaceutico(Long id) {
        Farmaceutico f = new Farmaceutico("Dra. Ana", "15350946056", "CE-12345");
        f.setId(id);
        f.setMatricula("FRM-1");
        f.setAtivo(true);
        return f;
    }

    private Cliente criarCliente(Long id, int pontos) {
        Cliente c = new Cliente("Maria", "52998224725");
        c.setId(id);
        c.setFidelidadePontos(pontos);
        c.setAtivo(true);
        return c;
    }

    private Cosmetico criarCosmetico(Long id, BigDecimal preco) {
        Cosmetico c = new Cosmetico("Protetor Solar", "Marca", preco, "7890001");
        c.setId(id);
        c.setCategoriaUso(CategoriaUsoCosmetico.PELE);
        c.setAtivo(true);
        return c;
    }

    private Medicamento criarMedicamento(Long id, CategoriaRegulatoria cat, BigDecimal preco) {
        Medicamento m = new Medicamento("Med " + id, "Lab", preco, "789000" + id);
        m.setId(id);
        m.setPrincipioAtivo("Princípio");
        m.setDosagem("10mg");
        m.setTipo(TipoMedicamento.OUTRO);
        m.setCategoriaRegulatoria(cat);
        m.setAtivo(true);
        return m;
    }

    private LoteEstoque criarLote(Long id, model.Produto produto, int qtd, int diasValidade) {
        LoteEstoque lote = new LoteEstoque(produto, "L-" + id, LocalDate.now().plusDays(diasValidade), qtd);
        lote.setId(id);
        lote.setAtivo(true);
        return lote;
    }

    private ItemVenda item(model.Produto produto, int qtd) {
        ItemVenda iv = new ItemVenda();
        iv.setProduto(produto);
        iv.setQuantidade(qtd);
        return iv;
    }

    @Test
    void deveFinalizarVendaAnonimaLivreComBaixaFefoERecalculoDePreco() {
        Funcionario atendente = criarAtendente(1L);
        Cosmetico cosm = criarCosmetico(10L, new BigDecimal("25.50"));
        LoteEstoque lote1 = criarLote(100L, cosm, 2, 10);
        LoteEstoque lote2 = criarLote(101L, cosm, 5, 60);

        Venda venda = new Venda(atendente);
        // Preço informado errado pelo chamador deve ser ignorado em favor do catálogo
        ItemVenda iv = new ItemVenda(venda, cosm, null, 4, new BigDecimal("1.00"));
        venda.setItens(List.of(iv));

        when(funcionarioDAO.buscarPorId(1L)).thenReturn(Optional.of(atendente));
        when(produtoDAO.buscarPorId(10L)).thenReturn(Optional.of(cosm));
        when(loteDAO.listarDisponiveisPorProduto(10L)).thenReturn(List.of(lote1, lote2));

        Venda resultado = vendaService.finalizarVenda(venda);

        assertEquals(StatusVenda.CONCLUIDA, resultado.getStatus());
        assertEquals(new BigDecimal("102.00"), resultado.getValorTotal());
        assertEquals(2, resultado.getItens().size());
        assertEquals(0, lote1.getQuantidade());
        assertEquals(3, lote2.getQuantidade());
        verify(loteDAO, times(2)).atualizar(any());
        verify(vendaDAO).inserir(venda);
        verify(receitaDAO, never()).atualizar(any());
        verify(clienteDAO, never()).atualizar(any());
    }

    @Test
    void deveFinalizarVendaControladoAssumindoVendedorFarmaceuticoRetendoReceitaECreditandoPontos() {
        Farmaceutico farmVendedor = criarFarmaceutico(2L);
        Cliente cliente = criarCliente(5L, 10);
        Medicamento controlado = criarMedicamento(20L, CategoriaRegulatoria.CONTROLADO, new BigDecimal("35.00"));
        LoteEstoque lote = criarLote(200L, controlado, 10, 90);

        Receita receita = new Receita(cliente, "REC-99", LocalDate.now(), "Dr. Marcos", "CE-12345", false);
        receita.setId(50L);
        receita.adicionarItem(controlado, 2);

        Venda venda = new Venda(farmVendedor);
        venda.setCliente(cliente);
        venda.setReceita(receita);
        venda.setItens(List.of(item(controlado, 2)));

        when(funcionarioDAO.buscarPorId(2L)).thenReturn(Optional.of(farmVendedor));
        when(clienteDAO.buscarPorId(5L)).thenReturn(Optional.of(cliente));
        when(produtoDAO.buscarPorId(20L)).thenReturn(Optional.of(controlado));
        when(receitaDAO.buscarPorId(50L)).thenReturn(Optional.of(receita));
        when(loteDAO.listarDisponiveisPorProduto(20L)).thenReturn(List.of(lote));

        Venda resultado = vendaService.finalizarVenda(venda);

        assertEquals(StatusVenda.CONCLUIDA, resultado.getStatus());
        assertEquals(farmVendedor, resultado.getFarmaceutico());
        assertEquals(new BigDecimal("70.00"), resultado.getValorTotal());
        assertTrue(receita.isRetida());
        assertEquals(17, cliente.getFidelidadePontos()); // 10 + (70 / 10)
        verify(receitaDAO).atualizar(receita);
        verify(clienteDAO).atualizar(cliente);
        verify(vendaDAO).inserir(venda);
    }

    @Test
    void deveFalharQuandoHouverViolacoesDeValidacaoOuRegraDeNegocioNaVenda() {
        assertThrows(ValidacaoException.class, () -> vendaService.finalizarVenda(null));

        Funcionario atendente = criarAtendente(1L);
        Venda semItens = new Venda(atendente);
        assertThrows(RegraNegocioException.class, () -> vendaService.finalizarVenda(semItens));

        // Cliente informado sem ID não deve ser silenciado para anônimo
        Venda clienteSemId = new Venda(atendente);
        clienteSemId.setCliente(new Cliente("Sem ID", "52998224725"));
        clienteSemId.setItens(List.of(item(criarCosmetico(10L, new BigDecimal("10.00")), 1)));
        when(funcionarioDAO.buscarPorId(1L)).thenReturn(Optional.of(atendente));
        assertThrows(ValidacaoException.class, () -> vendaService.finalizarVenda(clienteSemId));

        // Produto com preço inválido (nulo ou zero)
        Cosmetico precoZero = criarCosmetico(10L, BigDecimal.ZERO);
        Venda vendaPrecoZero = new Venda(atendente);
        vendaPrecoZero.setItens(List.of(item(precoZero, 1)));
        when(produtoDAO.buscarPorId(10L)).thenReturn(Optional.of(precoZero));
        assertThrows(RegraNegocioException.class, () -> vendaService.finalizarVenda(vendaPrecoZero));

        // Controlado sem receita
        Medicamento controlado = criarMedicamento(20L, CategoriaRegulatoria.CONTROLADO, new BigDecimal("50.00"));
        Cliente cliente = criarCliente(5L, 0);
        Venda controladoSemReceita = new Venda(atendente);
        controladoSemReceita.setCliente(cliente);
        controladoSemReceita.setItens(List.of(item(controlado, 1)));
        when(clienteDAO.buscarPorId(5L)).thenReturn(Optional.of(cliente));
        when(produtoDAO.buscarPorId(20L)).thenReturn(Optional.of(controlado));
        assertThrows(RegraNegocioException.class, () -> vendaService.finalizarVenda(controladoSemReceita));

        // Quantidade acima da prescrita na receita
        Receita receita = new Receita(cliente, "REC-1", LocalDate.now(), "Dr. X", "CE-12345", false);
        receita.setId(50L);
        receita.adicionarItem(controlado, 1);
        Venda acimaPrescrito = new Venda(atendente);
        acimaPrescrito.setCliente(cliente);
        acimaPrescrito.setReceita(receita);
        acimaPrescrito.setItens(List.of(item(controlado, 3)));
        when(receitaDAO.buscarPorId(50L)).thenReturn(Optional.of(receita));
        assertThrows(RegraNegocioException.class, () -> vendaService.finalizarVenda(acimaPrescrito));

        // Controlado com receita válida, porém sem farmacêutico responsável
        Venda semFarmaceutico = new Venda(atendente);
        semFarmaceutico.setCliente(cliente);
        semFarmaceutico.setReceita(receita);
        semFarmaceutico.setItens(List.of(item(controlado, 1)));
        assertThrows(RegraNegocioException.class, () -> vendaService.finalizarVenda(semFarmaceutico));

        // Farmacêutico responsável que na verdade é apenas atendente
        Venda responsavelInvalido = new Venda(atendente);
        responsavelInvalido.setCliente(cliente);
        responsavelInvalido.setReceita(receita);
        responsavelInvalido.setFarmaceutico(criarFarmaceutico(99L));
        responsavelInvalido.setItens(List.of(item(controlado, 1)));
        when(funcionarioDAO.buscarPorId(99L)).thenReturn(Optional.of(atendente));
        assertThrows(RegraNegocioException.class, () -> vendaService.finalizarVenda(responsavelInvalido));
    }

    @Test
    void deveExecutarCommitERollbackJdbcCorretamenteNaTransacaoDeVenda() throws SQLException {
        Connection conn = mock(Connection.class);
        VendaDAO txVendaDAO = mock(VendaDAO.class);
        LoteEstoqueDAO txLoteDAO = mock(LoteEstoqueDAO.class);
        ReceitaDAO txReceitaDAO = mock(ReceitaDAO.class);
        ClienteDAO txClienteDAO = mock(ClienteDAO.class);

        VendaService txService = new VendaService(
                vendaDAO, produtoDAO, loteDAO, clienteDAO, funcionarioDAO, receitaDAO,
                () -> conn,
                c -> new VendaService.TxDaos(txVendaDAO, txLoteDAO, txReceitaDAO, txClienteDAO)
        );

        Funcionario atendente = criarAtendente(1L);
        Cliente cliente = criarCliente(5L, 10);
        Medicamento retencao = criarMedicamento(30L, CategoriaRegulatoria.RETENCAO, new BigDecimal("20.00"));
        LoteEstoque lote = criarLote(300L, retencao, 10, 30);
        Receita receita = new Receita(cliente, "REC-TX", LocalDate.now(), "Dr. Z", "CE-12345", false);
        receita.setId(60L);
        receita.adicionarItem(retencao, 2);

        Venda venda = new Venda(atendente);
        venda.setCliente(cliente);
        venda.setReceita(receita);
        venda.setItens(List.of(item(retencao, 2)));

        when(funcionarioDAO.buscarPorId(1L)).thenReturn(Optional.of(atendente));
        when(clienteDAO.buscarPorId(5L)).thenReturn(Optional.of(cliente));
        when(produtoDAO.buscarPorId(30L)).thenReturn(Optional.of(retencao));
        when(receitaDAO.buscarPorId(60L)).thenReturn(Optional.of(receita));
        when(txLoteDAO.listarDisponiveisPorProduto(30L)).thenReturn(List.of(lote));

        // 1. Cenário de falha na persistência da receita após inserir venda -> rollback e restauração em memória
        doThrow(new PersistenciaException("Falha simulada")).when(txReceitaDAO).atualizar(any());

        assertThrows(PersistenciaException.class, () -> txService.finalizarVenda(venda));

        verify(conn).setAutoCommit(false);
        verify(conn).rollback();
        verify(conn, never()).commit();
        verify(conn).setAutoCommit(true);
        assertEquals(StatusVenda.EM_ABERTO, venda.getStatus());
        assertFalse(receita.isRetida());
        assertEquals(10, cliente.getFidelidadePontos());

        // 2. Cenário de sucesso -> commit
        reset(conn, txReceitaDAO);
        lote.setQuantidade(10);
        txService.finalizarVenda(venda);

        verify(conn).setAutoCommit(false);
        verify(conn).commit();
        verify(conn).setAutoCommit(true);
        assertEquals(StatusVenda.CONCLUIDA, venda.getStatus());
        assertTrue(receita.isRetida());
        assertEquals(14, cliente.getFidelidadePontos());
    }

    @Test
    void deveCancelarVendaConcluidaEstornarLotesEPontosEFalharNosCenariosInvalidos() {
        Funcionario atendente = criarAtendente(1L);
        Cliente cliente = criarCliente(5L, 3);
        Cosmetico cosm = criarCosmetico(10L, new BigDecimal("25.00"));
        LoteEstoque lote = criarLote(100L, cosm, 8, 30);

        Venda venda = new Venda(atendente);
        venda.setId(77L);
        venda.setCliente(cliente);
        venda.setStatus(StatusVenda.CONCLUIDA);
        venda.adicionarItem(cosm, lote, 2, new BigDecimal("25.00"));
        venda.calcularTotal(); // R$ 50,00 -> 5 pontos (cliente só tem 3, saldo deve ficar 0)

        when(vendaDAO.buscarPorId(77L)).thenReturn(Optional.of(venda));
        when(loteDAO.buscarPorId(100L)).thenReturn(Optional.of(lote));
        when(clienteDAO.buscarPorId(5L)).thenReturn(Optional.of(cliente));

        vendaService.cancelarVenda(77L);

        assertEquals(StatusVenda.CANCELADA, venda.getStatus());
        assertEquals(10, lote.getQuantidade());
        assertEquals(0, cliente.getFidelidadePontos());
        verify(vendaDAO).atualizarStatus(77L, StatusVenda.CANCELADA);

        // Tentar cancelar novamente deve falhar
        assertThrows(RegraNegocioException.class, () -> vendaService.cancelarVenda(77L));
        assertThrows(ValidacaoException.class, () -> vendaService.cancelarVenda(null));

        // Venda EM_ABERTO não pode ser cancelada por esta operação
        Venda emAberto = new Venda(atendente);
        emAberto.setId(78L);
        when(vendaDAO.buscarPorId(78L)).thenReturn(Optional.of(emAberto));
        assertThrows(RegraNegocioException.class, () -> vendaService.cancelarVenda(78L));
    }

    @Test
    void deveValidarPeriodoECalculoDePontosFidelidade() {
        LocalDateTime agora = LocalDateTime.now();
        when(vendaDAO.listarPorPeriodo(agora.minusDays(1), agora)).thenReturn(List.of());

        assertNotNull(vendaService.listarPorPeriodo(agora.minusDays(1), agora));
        assertThrows(ValidacaoException.class, () -> vendaService.listarPorPeriodo(null, agora));
        assertThrows(ValidacaoException.class, () -> vendaService.listarPorPeriodo(agora, agora.minusDays(1)));

        assertEquals(0, vendaService.calcularPontosFidelidade(null));
        assertEquals(0, vendaService.calcularPontosFidelidade(new BigDecimal("-5.00")));
        assertEquals(0, vendaService.calcularPontosFidelidade(new BigDecimal("9.99")));
        assertEquals(1, vendaService.calcularPontosFidelidade(new BigDecimal("10.00")));
        assertEquals(2, vendaService.calcularPontosFidelidade(new BigDecimal("29.99")));
    }
}
