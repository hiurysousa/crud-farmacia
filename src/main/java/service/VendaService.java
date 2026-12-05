package service;

import dao.ClienteDAO;
import dao.DaoFactory;
import dao.FuncionarioDAO;
import dao.LoteEstoqueDAO;
import dao.ProdutoDAO;
import dao.ReceitaDAO;
import dao.VendaDAO;
import db.DataBase;
import exception.PersistenciaException;
import exception.RegraNegocioException;
import exception.ValidacaoException;
import model.Cliente;
import model.Farmaceutico;
import model.Funcionario;
import model.ItemReceita;
import model.ItemVenda;
import model.LoteEstoque;
import model.Medicamento;
import model.Produto;
import model.Receita;
import model.Venda;
import model.enums.CategoriaRegulatoria;
import model.enums.StatusVenda;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

public class VendaService {

    // 1 ponto a cada R$ 10,00
    private static final BigDecimal REAIS_POR_PONTO = new BigDecimal("10.00");

    record TxDaos(VendaDAO vendaDAO, LoteEstoqueDAO loteDAO, ReceitaDAO receitaDAO, ClienteDAO clienteDAO) {}

    private final VendaDAO vendaDAO;
    private final ProdutoDAO produtoDAO;
    private final LoteEstoqueDAO loteDAO;
    private final ClienteDAO clienteDAO;
    private final FuncionarioDAO funcionarioDAO;
    private final ReceitaDAO receitaDAO;
    private final Supplier<Connection> connectionSupplier;
    private final Function<Connection, TxDaos> txDaosFactory;

    public VendaService() {
        this(
                DaoFactory.createVendaDAO(),
                DaoFactory.createProdutoDAO(),
                DaoFactory.createLoteEstoqueDAO(),
                DaoFactory.createClienteDAO(),
                DaoFactory.createFuncionarioDAO(),
                DaoFactory.createReceitaDAO(),
                DataBase::getConnection,
                conn -> new TxDaos(
                        DaoFactory.createVendaDAO(conn),
                        DaoFactory.createLoteEstoqueDAO(conn),
                        DaoFactory.createReceitaDAO(conn),
                        DaoFactory.createClienteDAO(conn)
                )
        );
    }

    public VendaService(VendaDAO vendaDAO, ProdutoDAO produtoDAO, LoteEstoqueDAO loteDAO,
                        ClienteDAO clienteDAO, FuncionarioDAO funcionarioDAO, ReceitaDAO receitaDAO) {
        this(vendaDAO, produtoDAO, loteDAO, clienteDAO, funcionarioDAO, receitaDAO, null, null);
    }

    VendaService(VendaDAO vendaDAO, ProdutoDAO produtoDAO, LoteEstoqueDAO loteDAO,
                 ClienteDAO clienteDAO, FuncionarioDAO funcionarioDAO, ReceitaDAO receitaDAO,
                 Supplier<Connection> connectionSupplier, Function<Connection, TxDaos> txDaosFactory) {
        this.vendaDAO = Objects.requireNonNull(vendaDAO, "VendaDAO não pode ser nulo");
        this.produtoDAO = Objects.requireNonNull(produtoDAO, "ProdutoDAO não pode ser nulo");
        this.loteDAO = Objects.requireNonNull(loteDAO, "LoteEstoqueDAO não pode ser nulo");
        this.clienteDAO = Objects.requireNonNull(clienteDAO, "ClienteDAO não pode ser nulo");
        this.funcionarioDAO = Objects.requireNonNull(funcionarioDAO, "FuncionarioDAO não pode ser nulo");
        this.receitaDAO = Objects.requireNonNull(receitaDAO, "ReceitaDAO não pode ser nulo");
        this.connectionSupplier = connectionSupplier;
        this.txDaosFactory = txDaosFactory;
    }

    // Finaliza a venda em transação única: baixa FEFO, grava venda/itens, retém receita e credita pontos
    public Venda finalizarVenda(Venda venda) {
        validarEstruturaBasica(venda);

        Funcionario vendedor = funcionarioDAO.buscarPorId(venda.getFuncionario().getId())
                .orElseThrow(() -> new RegraNegocioException("Funcionário vendedor não encontrado."));
        if (!vendedor.isAtivo()) {
            throw new RegraNegocioException("Funcionário vendedor está desativado e não pode registrar vendas.");
        }
        venda.setFuncionario(vendedor);

        Cliente cliente = null;
        if (venda.getCliente() != null) {
            if (venda.getCliente().getId() == null) {
                throw new ValidacaoException("O cliente informado deve possuir um ID válido.");
            }
            cliente = clienteDAO.buscarPorId(venda.getCliente().getId())
                    .orElseThrow(() -> new RegraNegocioException("Cliente informado não encontrado."));
            if (!cliente.isAtivo()) {
                throw new RegraNegocioException("O cliente informado está desativado.");
            }
            venda.setCliente(cliente);
        }

        // Agrupa quantidades por produto e valida catálogo/preço vigente
        Map<Long, Integer> qtdPorProduto = new HashMap<>();
        Map<Long, Produto> produtosCatalogo = new HashMap<>();

        for (ItemVenda item : venda.getItens()) {
            if (item == null || item.getProduto() == null || item.getProduto().getId() == null) {
                throw new ValidacaoException("Todos os itens da venda devem referenciar um produto válido.");
            }
            if (item.getQuantidade() <= 0) {
                throw new ValidacaoException("A quantidade de cada item deve ser maior que zero.");
            }

            Long prodId = item.getProduto().getId();
            Produto produto = produtosCatalogo.computeIfAbsent(prodId, id ->
                    produtoDAO.buscarPorId(id)
                            .orElseThrow(() -> new RegraNegocioException("Produto ID " + id + " não encontrado no catálogo."))
            );

            if (!produto.isAtivo()) {
                throw new RegraNegocioException("O produto '" + produto.getNome() + "' está desativado e não pode ser vendido.");
            }
            if (produto.getPreco() == null || produto.getPreco().compareTo(BigDecimal.ZERO) <= 0) {
                throw new RegraNegocioException("O produto '" + produto.getNome() + "' possui preço inválido para venda.");
            }

            try {
                qtdPorProduto.merge(prodId, item.getQuantidade(), Math::addExact);
            } catch (ArithmeticException ex) {
                throw new ValidacaoException("Quantidade total excede o limite suportado para o produto '" + produto.getNome() + "'.");
            }
        }

        // Regras regulatórias (receita, retenção e farmacêutico responsável)
        boolean exigeReceita = false;
        boolean exigeRetencao = false;
        boolean exigeFarmaceutico = false;

        for (Produto produto : produtosCatalogo.values()) {
            if (produto instanceof Medicamento med) {
                CategoriaRegulatoria cat = med.getCategoriaRegulatoria();
                if (cat == CategoriaRegulatoria.RECEITA_SIMPLES) {
                    exigeReceita = true;
                } else if (cat == CategoriaRegulatoria.RETENCAO) {
                    exigeReceita = true;
                    exigeRetencao = true;
                } else if (cat == CategoriaRegulatoria.CONTROLADO) {
                    exigeReceita = true;
                    exigeRetencao = true;
                    exigeFarmaceutico = true;
                }
            }
        }

        Receita receitaValidada = null;
        if (exigeReceita || venda.getReceita() != null) {
            if (venda.getReceita() != null && venda.getReceita().getId() == null) {
                throw new ValidacaoException("A receita informada deve possuir um ID válido.");
            }
            receitaValidada = validarReceitaParaItens(venda, cliente, qtdPorProduto, produtosCatalogo, exigeReceita);
            venda.setReceita(receitaValidada);
        }

        if (exigeFarmaceutico || venda.getFarmaceutico() != null) {
            if (venda.getFarmaceutico() != null && venda.getFarmaceutico().getId() == null) {
                throw new ValidacaoException("O farmacêutico informado deve possuir um ID válido.");
            }
            validarFarmaceuticoResponsavel(venda, vendedor);
        }

        final Cliente clienteFinal = cliente;
        final Receita receitaFinal = receitaValidada;
        final boolean deveReterReceita = exigeRetencao && receitaValidada != null;
        final StatusVenda statusOriginal = venda.getStatus();
        final List<ItemVenda> itensOriginais = new ArrayList<>(venda.getItens());
        final BigDecimal valorOriginal = venda.getValorTotal();
        final LocalDateTime dataOriginal = venda.getDataHora();
        final boolean retidaOriginal = receitaFinal != null && receitaFinal.isRetida();
        final int pontosOriginais = clienteFinal != null ? clienteFinal.getFidelidadePontos() : 0;

        Connection conn = null;
        boolean gerenciaConexao = connectionSupplier != null && txDaosFactory != null;
        try {
            TxDaos txDaos;
            if (gerenciaConexao) {
                conn = connectionSupplier.get();
                conn.setAutoCommit(false);
                txDaos = txDaosFactory.apply(conn);
            } else {
                txDaos = new TxDaos(vendaDAO, loteDAO, receitaDAO, clienteDAO);
            }

            List<ItemVenda> itensFinaisCongelados = new ArrayList<>();
            BigDecimal valorTotalVenda = BigDecimal.ZERO;

            // Baixa FEFO e congelamento do preço unitário
            for (Map.Entry<Long, Integer> entry : qtdPorProduto.entrySet()) {
                Long produtoId = entry.getKey();
                int quantidadeNecessaria = entry.getValue();
                Produto produto = produtosCatalogo.get(produtoId);

                List<LoteEstoque> lotesDisponiveis = txDaos.loteDAO().listarDisponiveisPorProduto(produtoId);
                int saldoTotal = lotesDisponiveis.stream().mapToInt(LoteEstoque::getQuantidade).sum();

                if (saldoTotal < quantidadeNecessaria) {
                    throw new RegraNegocioException("Estoque insuficiente para '" + produto.getNome()
                            + "'. Disponível: " + saldoTotal + ", Solicitado: " + quantidadeNecessaria);
                }

                BigDecimal precoUnitario = produto.getPreco().setScale(2, RoundingMode.HALF_UP);
                int restante = quantidadeNecessaria;

                for (LoteEstoque lote : lotesDisponiveis) {
                    if (restante <= 0) {
                        break;
                    }

                    int deducao = Math.min(lote.getQuantidade(), restante);
                    lote.setQuantidade(lote.getQuantidade() - deducao);
                    txDaos.loteDAO().atualizar(lote);

                    BigDecimal subtotalItem = precoUnitario
                            .multiply(BigDecimal.valueOf(deducao))
                            .setScale(2, RoundingMode.HALF_UP);

                    ItemVenda itemCongelado = new ItemVenda();
                    itemCongelado.setVenda(venda);
                    itemCongelado.setProduto(produto);
                    itemCongelado.setLote(lote);
                    itemCongelado.setQuantidade(deducao);
                    itemCongelado.setValorUnitario(precoUnitario);
                    itemCongelado.setSubtotal(subtotalItem);

                    itensFinaisCongelados.add(itemCongelado);
                    valorTotalVenda = valorTotalVenda.add(subtotalItem);
                    restante -= deducao;
                }
            }

            venda.setDataHora(LocalDateTime.now());
            venda.setStatus(StatusVenda.CONCLUIDA);
            venda.setItens(itensFinaisCongelados);
            venda.setValorTotal(valorTotalVenda.setScale(2, RoundingMode.HALF_UP));

            txDaos.vendaDAO().inserir(venda);

            if (deveReterReceita) {
                receitaFinal.setRetida(true);
                txDaos.receitaDAO().atualizar(receitaFinal);
            }

            if (clienteFinal != null) {
                int pontosGanhos = calcularPontosFidelidade(valorTotalVenda);
                if (pontosGanhos > 0) {
                    clienteFinal.setFidelidadePontos(clienteFinal.getFidelidadePontos() + pontosGanhos);
                    txDaos.clienteDAO().atualizar(clienteFinal);
                }
            }

            if (gerenciaConexao) {
                conn.commit();
            }
            return venda;

        } catch (RuntimeException e) {
            if (gerenciaConexao) {
                realizarRollback(conn);
            }
            restaurarEstadoVendaEmMemoria(venda, statusOriginal, itensOriginais, valorOriginal, dataOriginal,
                    receitaFinal, retidaOriginal, clienteFinal, pontosOriginais);
            throw e;
        } catch (SQLException e) {
            if (gerenciaConexao) {
                realizarRollback(conn);
            }
            restaurarEstadoVendaEmMemoria(venda, statusOriginal, itensOriginais, valorOriginal, dataOriginal,
                    receitaFinal, retidaOriginal, clienteFinal, pontosOriginais);
            throw new PersistenciaException("Erro de banco de dados ao concluir a venda: " + e.getMessage(), e);
        } finally {
            if (gerenciaConexao) {
                restaurarAutoCommit(conn);
            }
        }
    }

    // Cancela a venda em transação: estorna lotes, abate pontos e altera status para CANCELADA
    public void cancelarVenda(Long vendaId) {
        if (vendaId == null) {
            throw new ValidacaoException("O ID da venda não pode ser nulo.");
        }

        Venda vendaPrevia = vendaDAO.buscarPorId(vendaId)
                .orElseThrow(() -> new RegraNegocioException("Venda com ID " + vendaId + " não encontrada."));

        validarElegibilidadeCancelamento(vendaPrevia);

        Connection conn = null;
        boolean gerenciaConexao = connectionSupplier != null && txDaosFactory != null;
        Venda venda = vendaPrevia;
        StatusVenda statusOriginal = vendaPrevia.getStatus();

        try {
            TxDaos txDaos;
            if (gerenciaConexao) {
                conn = connectionSupplier.get();
                conn.setAutoCommit(false);
                txDaos = txDaosFactory.apply(conn);
                venda = txDaos.vendaDAO().buscarPorId(vendaId)
                        .orElseThrow(() -> new RegraNegocioException("Venda com ID " + vendaId + " não encontrada."));
                statusOriginal = venda.getStatus();
                validarElegibilidadeCancelamento(venda);
            } else {
                txDaos = new TxDaos(vendaDAO, loteDAO, receitaDAO, clienteDAO);
            }

            if (venda.getItens() != null) {
                for (ItemVenda item : venda.getItens()) {
                    if (item == null || item.getLote() == null || item.getLote().getId() == null) {
                        throw new RegraNegocioException("Item da venda sem lote válido associado para estorno.");
                    }
                    if (item.getQuantidade() <= 0) {
                        throw new RegraNegocioException("Item da venda possui quantidade inválida para estorno.");
                    }

                    LoteEstoque lote = txDaos.loteDAO().buscarPorId(item.getLote().getId())
                            .orElseThrow(() -> new RegraNegocioException(
                                    "Lote ID " + item.getLote().getId() + " não encontrado para estorno."));

                    if (lote.getQuantidade() > Integer.MAX_VALUE - item.getQuantidade()) {
                        throw new RegraNegocioException("A quantidade estornada excede o limite máximo do lote.");
                    }

                    lote.setQuantidade(lote.getQuantidade() + item.getQuantidade());
                    txDaos.loteDAO().atualizar(lote);
                }
            }

            if (venda.getCliente() != null && venda.getCliente().getId() != null) {
                Cliente cliente = txDaos.clienteDAO().buscarPorId(venda.getCliente().getId())
                        .orElseThrow(() -> new RegraNegocioException("Cliente da venda não encontrado para estorno de pontos."));

                int pontosEstornar = calcularPontosFidelidade(venda.getValorTotal());
                if (pontosEstornar > 0) {
                    int novoSaldo = Math.max(0, cliente.getFidelidadePontos() - pontosEstornar);
                    cliente.setFidelidadePontos(novoSaldo);
                    txDaos.clienteDAO().atualizar(cliente);
                }
            }

            venda.setStatus(StatusVenda.CANCELADA);
            txDaos.vendaDAO().atualizarStatus(venda.getId(), StatusVenda.CANCELADA);

            if (gerenciaConexao) {
                conn.commit();
            }

        } catch (RuntimeException e) {
            if (gerenciaConexao) {
                realizarRollback(conn);
            }
            venda.setStatus(statusOriginal);
            throw e;
        } catch (SQLException e) {
            if (gerenciaConexao) {
                realizarRollback(conn);
            }
            venda.setStatus(statusOriginal);
            throw new PersistenciaException("Erro de banco de dados ao cancelar a venda: " + e.getMessage(), e);
        } finally {
            if (gerenciaConexao) {
                restaurarAutoCommit(conn);
            }
        }
    }

    public Venda buscarPorId(Long id) {
        if (id == null) {
            throw new ValidacaoException("O ID da venda não pode ser nulo.");
        }
        return vendaDAO.buscarPorId(id)
                .orElseThrow(() -> new RegraNegocioException("Venda com ID " + id + " não encontrada."));
    }

    public List<Venda> listarTodas() {
        return vendaDAO.listarTodas();
    }

    public List<Venda> listarPorPeriodo(LocalDateTime inicio, LocalDateTime fim) {
        if (inicio == null || fim == null) {
            throw new ValidacaoException("As datas de início e fim são obrigatórias.");
        }
        if (inicio.isAfter(fim)) {
            throw new ValidacaoException("A data/hora de início não pode ser posterior à data/hora de fim.");
        }
        return vendaDAO.listarPorPeriodo(inicio, fim);
    }

    private void validarElegibilidadeCancelamento(Venda venda) {
        if (venda.getStatus() == StatusVenda.CANCELADA) {
            throw new RegraNegocioException("Esta venda já se encontra cancelada.");
        }
        if (venda.getStatus() != StatusVenda.CONCLUIDA) {
            throw new RegraNegocioException("Apenas vendas concluídas podem ser canceladas por esta operação.");
        }
    }

    private void validarEstruturaBasica(Venda venda) {
        if (venda == null) {
            throw new ValidacaoException("A venda não pode ser nula.");
        }
        if (venda.getFuncionario() == null || venda.getFuncionario().getId() == null) {
            throw new ValidacaoException("O funcionário responsável pelo atendimento é obrigatório.");
        }
        if (venda.getItens() == null || venda.getItens().isEmpty()) {
            throw new RegraNegocioException("A venda deve conter pelo menos um item.");
        }
        if (venda.getStatus() == StatusVenda.CONCLUIDA || venda.getStatus() == StatusVenda.CANCELADA) {
            throw new RegraNegocioException("Não é possível alterar ou reprocessar uma venda já finalizada ou cancelada.");
        }
    }

    private Receita validarReceitaParaItens(Venda venda, Cliente cliente,
                                            Map<Long, Integer> qtdPorProduto,
                                            Map<Long, Produto> produtosCatalogo,
                                            boolean exigeReceita) {
        if (cliente == null) {
            String msg = exigeReceita
                    ? "A venda contém medicamentos controlados/tarjados e exige um cliente identificado."
                    : "Vendas com receita médica vinculada exigem um cliente identificado.";
            throw new RegraNegocioException(msg);
        }
        if (venda.getReceita() == null || venda.getReceita().getId() == null) {
            throw new RegraNegocioException("A venda contém medicamentos que exigem receita médica válida.");
        }

        Receita receita = receitaDAO.buscarPorId(venda.getReceita().getId())
                .orElseThrow(() -> new RegraNegocioException("Receita médica informada não foi encontrada."));

        if (receita.getCliente() == null || !cliente.getId().equals(receita.getCliente().getId())) {
            throw new RegraNegocioException("A receita médica pertence a outro cliente.");
        }
        if (receita.isRetida()) {
            throw new RegraNegocioException("A receita médica informada já foi retida anteriormente e não pode ser reutilizada.");
        }
        if (receita.getDataEmissao() != null && receita.getDataEmissao().isAfter(LocalDate.now())) {
            throw new RegraNegocioException("A receita médica informada possui data de emissão futura e não pode ser utilizada.");
        }
        if (receita.getItens() == null || receita.getItens().isEmpty()) {
            throw new RegraNegocioException("A receita médica informada não possui medicamentos prescritos.");
        }

        // Mapeia medicamentos prescritos na receita
        Map<Long, Integer> prescritos = new HashMap<>();
        for (ItemReceita itemRec : receita.getItens()) {
            if (itemRec == null || itemRec.getMedicamento() == null || itemRec.getMedicamento().getId() == null) {
                throw new RegraNegocioException("A receita médica contém um item inválido sem medicamento identificado.");
            }
            if (itemRec.getQuantidadePrescrita() <= 0) {
                throw new RegraNegocioException("A receita médica contém item com quantidade prescrita inválida.");
            }
            prescritos.merge(itemRec.getMedicamento().getId(), itemRec.getQuantidadePrescrita(), Integer::sum);
        }

        // Verifica se todo medicamento que exige receita consta na prescrição em quantidade suficiente
        for (Map.Entry<Long, Produto> entry : produtosCatalogo.entrySet()) {
            if (entry.getValue() instanceof Medicamento med
                    && med.getCategoriaRegulatoria() != CategoriaRegulatoria.LIVRE) {

                Integer qtdPrescrita = prescritos.get(med.getId());
                int qtdComprada = qtdPorProduto.get(med.getId());

                if (qtdPrescrita == null) {
                    throw new RegraNegocioException("O medicamento '" + med.getNome()
                            + "' não consta na receita médica apresentada.");
                }
                if (qtdComprada > qtdPrescrita) {
                    throw new RegraNegocioException("A quantidade solicitada de '" + med.getNome()
                            + "' (" + qtdComprada + ") excede a quantidade prescrita na receita (" + qtdPrescrita + ").");
                }
            }
        }

        return receita;
    }

    private void validarFarmaceuticoResponsavel(Venda venda, Funcionario vendedor) {
        // Se nenhum farmacêutico foi informado e o vendedor for farmacêutico ativo, assume ele
        if (venda.getFarmaceutico() == null && vendedor instanceof Farmaceutico farmVendedor) {
            validarDadosFarmaceutico(farmVendedor);
            venda.setFarmaceutico(farmVendedor);
            return;
        }

        if (venda.getFarmaceutico() == null || venda.getFarmaceutico().getId() == null) {
            throw new RegraNegocioException(
                    "Vendas contendo medicamentos CONTROLADOS exigem a identificação de um farmacêutico responsável.");
        }

        Funcionario func = funcionarioDAO.buscarPorId(venda.getFarmaceutico().getId())
                .orElseThrow(() -> new RegraNegocioException("Farmacêutico responsável não encontrado."));

        if (!(func instanceof Farmaceutico farmaceutico)) {
            throw new RegraNegocioException("O funcionário indicado como responsável técnico não é um farmacêutico.");
        }

        validarDadosFarmaceutico(farmaceutico);
        venda.setFarmaceutico(farmaceutico);
    }

    private void validarDadosFarmaceutico(Farmaceutico farmaceutico) {
        if (!farmaceutico.isAtivo()) {
            throw new RegraNegocioException("O farmacêutico responsável está desativado no sistema.");
        }
        if (farmaceutico.getCrf() == null || farmaceutico.getCrf().isBlank()) {
            throw new RegraNegocioException("O farmacêutico responsável não possui CRF ativo cadastrado.");
        }
    }

    public int calcularPontosFidelidade(BigDecimal valorTotal) {
        if (valorTotal == null || valorTotal.compareTo(BigDecimal.ZERO) <= 0) {
            return 0;
        }
        return valorTotal.divide(REAIS_POR_PONTO, 0, RoundingMode.DOWN).intValue();
    }

    private void restaurarEstadoVendaEmMemoria(Venda venda, StatusVenda statusOriginal, List<ItemVenda> itensOriginais,
                                               BigDecimal valorOriginal, LocalDateTime dataOriginal,
                                               Receita receitaFinal, boolean retidaOriginal,
                                               Cliente clienteFinal, int pontosOriginais) {
        venda.setStatus(statusOriginal);
        venda.setItens(itensOriginais);
        venda.setValorTotal(valorOriginal);
        venda.setDataHora(dataOriginal);
        if (receitaFinal != null) {
            receitaFinal.setRetida(retidaOriginal);
        }
        if (clienteFinal != null) {
            clienteFinal.setFidelidadePontos(pontosOriginais);
        }
    }

    private void realizarRollback(Connection conn) {
        if (conn != null) {
            try {
                conn.rollback();
            } catch (SQLException ex) {
                System.err.println("Falha ao executar rollback da transação: " + ex.getMessage());
            }
        }
    }

    private void restaurarAutoCommit(Connection conn) {
        if (conn != null) {
            try {
                if (!conn.isClosed()) {
                    conn.setAutoCommit(true);
                }
            } catch (SQLException ex) {
                System.err.println("Falha ao restaurar auto-commit da conexão: " + ex.getMessage());
            }
        }
    }
}
