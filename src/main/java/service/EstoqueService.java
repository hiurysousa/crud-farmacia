package service;

import dao.DaoFactory;
import dao.LoteEstoqueDAO;
import dao.ProdutoDAO;
import exception.RegraNegocioException;
import exception.ValidacaoException;
import model.LoteEstoque;
import model.Produto;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class EstoqueService {

    public record AlocacaoLote(LoteEstoque lote, int quantidadeConsumida) {}

    private final LoteEstoqueDAO loteDAO;
    private final ProdutoDAO produtoDAO;

    public EstoqueService() {
        this(DaoFactory.createLoteEstoqueDAO(), DaoFactory.createProdutoDAO());
    }

    public EstoqueService(LoteEstoqueDAO loteDAO, ProdutoDAO produtoDAO) {
        this.loteDAO = Objects.requireNonNull(loteDAO, "LoteEstoqueDAO não pode ser nulo");
        this.produtoDAO = Objects.requireNonNull(produtoDAO, "ProdutoDAO não pode ser nulo");
    }

    public void darEntradaLote(LoteEstoque lote) {
        validarLote(lote);

        if (!lote.isAtivo()) {
            throw new RegraNegocioException("Não é permitido dar entrada em um lote já desativado.");
        }

        String numeroLote = lote.getNumeroLote().trim();
        lote.setNumeroLote(numeroLote);
        Long produtoId = lote.getProduto().getId();

        Produto produto = produtoDAO.buscarPorId(produtoId)
                .orElseThrow(() -> new RegraNegocioException("Produto associado ao lote não foi encontrado."));
        if (!produto.isAtivo()) {
            throw new RegraNegocioException("Não é permitido cadastrar lote para um produto desativado.");
        }
        lote.setProduto(produto);

        if (loteDAO.buscarPorProdutoENumero(produtoId, numeroLote).isPresent()) {
            throw new RegraNegocioException("Já existe um lote cadastrado com o número '"
                    + numeroLote + "' para este produto.");
        }

        loteDAO.inserir(lote);
    }

    public void atualizarLote(LoteEstoque lote) {
        validarLoteParaAtualizacao(lote);

        String numeroLote = lote.getNumeroLote().trim();
        lote.setNumeroLote(numeroLote);
        Long produtoId = lote.getProduto().getId();

        LoteEstoque existente = loteDAO.buscarPorId(lote.getId())
                .orElseThrow(() -> new RegraNegocioException("Lote ID " + lote.getId() + " não encontrado para atualização."));

        if (existente.getProduto() == null || !Objects.equals(existente.getProduto().getId(), produtoId)) {
            throw new RegraNegocioException("Não é permitido alterar o produto vinculado a um lote existente.");
        }

        Produto produto = produtoDAO.buscarPorId(produtoId)
                .orElseThrow(() -> new RegraNegocioException("Produto associado ao lote não foi encontrado."));
        if (!existente.isAtivo() && lote.isAtivo() && !produto.isAtivo()) {
            throw new RegraNegocioException("Não é permitido reativar um lote de produto desativado.");
        }

        LocalDate hoje = LocalDate.now();
        if (!lote.getDataValidade().equals(existente.getDataValidade()) && lote.getDataValidade().isBefore(hoje)) {
            throw new RegraNegocioException("Não é permitido definir uma data de validade já expirada para o lote.");
        }
        if (lote.getDataValidade().isBefore(hoje) && lote.isAtivo()
                && (lote.getQuantidade() > existente.getQuantidade() || !existente.isAtivo())) {
            throw new RegraNegocioException("Não é permitido reativar ou incrementar a quantidade de um lote vencido.");
        }
        lote.setProduto(produto);

        loteDAO.buscarPorProdutoENumero(produtoId, numeroLote).ifPresent(outro -> {
            if (!outro.getId().equals(lote.getId())) {
                throw new RegraNegocioException("Já existe outro lote cadastrado com o número '"
                        + numeroLote + "' para este produto.");
            }
        });

        loteDAO.atualizar(lote);
    }

    public void desativarLote(Long loteId) {
        exigirId(loteId, "ID do lote não pode ser nulo.");
        LoteEstoque lote = loteDAO.buscarPorId(loteId)
                .orElseThrow(() -> new RegraNegocioException("Lote ID " + loteId + " não encontrado."));
        if (!lote.isAtivo()) {
            throw new RegraNegocioException("Este lote já se encontra desativado.");
        }
        loteDAO.desativar(loteId);
    }

    public List<LoteEstoque> listarPorProduto(Long produtoId) {
        exigirId(produtoId, "ID do produto inválido.");
        return loteDAO.listarPorProduto(produtoId);
    }

    public int consultarSaldoDisponivel(Long produtoId) {
        return somarSaldo(listarLotesDisponiveis(produtoId));
    }

    public List<LoteEstoque> listarLotesDisponiveis(Long produtoId) {
        exigirId(produtoId, "ID do produto inválido.");
        return loteDAO.listarDisponiveisPorProduto(produtoId);
    }

    public List<LoteEstoque> listarLotesVencidos() {
        return loteDAO.listarVencidos();
    }

    // Baixa FEFO (vencimento mais próximo primeiro); não gerencia transação
    public List<AlocacaoLote> baixarEstoqueFefo(Long produtoId, int quantidadeDesejada) {
        exigirId(produtoId, "ID do produto não pode ser nulo.");
        if (quantidadeDesejada <= 0) {
            throw new ValidacaoException("A quantidade solicitada para baixa deve ser maior que zero.");
        }

        Produto produto = produtoDAO.buscarPorId(produtoId)
                .orElseThrow(() -> new RegraNegocioException("Produto ID " + produtoId + " não encontrado."));
        if (!produto.isAtivo()) {
            throw new RegraNegocioException("Não é possível baixar estoque de um produto desativado.");
        }

        List<LoteEstoque> lotesFefo = loteDAO.listarDisponiveisPorProduto(produtoId);

        int saldoTotal = somarSaldo(lotesFefo);
        if (saldoTotal < quantidadeDesejada) {
            throw new RegraNegocioException("Estoque insuficiente para o produto ID " + produtoId
                    + ". Disponível: " + saldoTotal + ", Solicitado: " + quantidadeDesejada);
        }

        List<AlocacaoLote> alocacoes = new ArrayList<>();
        int restante = quantidadeDesejada;

        for (LoteEstoque lote : lotesFefo) {
            if (restante == 0) {
                break;
            }
            int deducao = Math.min(lote.getQuantidade(), restante);

            lote.setQuantidade(lote.getQuantidade() - deducao);
            loteDAO.atualizar(lote);

            alocacoes.add(new AlocacaoLote(lote, deducao));
            restante -= deducao;
        }

        return alocacoes;
    }

    public void estornarEstoque(Long loteId, int quantidadeEstornada) {
        exigirId(loteId, "ID do lote não pode ser nulo.");
        if (quantidadeEstornada <= 0) {
            throw new ValidacaoException("A quantidade a ser estornada deve ser maior que zero.");
        }

        LoteEstoque lote = loteDAO.buscarPorId(loteId)
                .orElseThrow(() -> new RegraNegocioException("Lote ID " + loteId + " não encontrado para estorno."));

        if (lote.getQuantidade() > Integer.MAX_VALUE - quantidadeEstornada) {
            throw new RegraNegocioException("A quantidade resultante do estorno excede o limite permitido.");
        }

        lote.setQuantidade(lote.getQuantidade() + quantidadeEstornada);
        loteDAO.atualizar(lote);
    }

    private static void validarLote(LoteEstoque lote) {
        if (lote == null) {
            throw new ValidacaoException("O lote não pode ser nulo.");
        }
        if (lote.getProduto() == null || lote.getProduto().getId() == null) {
            throw new ValidacaoException("O lote deve estar associado a um produto existente.");
        }
        if (lote.getNumeroLote() == null || lote.getNumeroLote().isBlank()) {
            throw new ValidacaoException("O número do lote é obrigatório.");
        }
        if (lote.getQuantidade() <= 0) {
            throw new ValidacaoException("A quantidade inicial do lote deve ser maior que zero.");
        }
        if (lote.getDataValidade() == null) {
            throw new ValidacaoException("A data de validade do lote é obrigatória.");
        }
        if (lote.getDataValidade().isBefore(LocalDate.now())) {
            throw new RegraNegocioException("Não é permitido cadastrar um lote com data de validade já expirada.");
        }
    }

    private static void validarLoteParaAtualizacao(LoteEstoque lote) {
        if (lote == null) {
            throw new ValidacaoException("O lote não pode ser nulo.");
        }
        exigirId(lote.getId(), "O ID do lote é obrigatório para atualização.");
        if (lote.getProduto() == null || lote.getProduto().getId() == null) {
            throw new ValidacaoException("O lote deve estar associado a um produto existente.");
        }
        if (lote.getNumeroLote() == null || lote.getNumeroLote().isBlank()) {
            throw new ValidacaoException("O número do lote é obrigatório.");
        }
        if (lote.getQuantidade() < 0) {
            throw new ValidacaoException("A quantidade do lote não pode ser negativa.");
        }
        if (lote.getDataValidade() == null) {
            throw new ValidacaoException("A data de validade do lote é obrigatória.");
        }
    }

    private static int somarSaldo(List<LoteEstoque> lotes) {
        return lotes.stream().mapToInt(LoteEstoque::getQuantidade).sum();
    }

    private static void exigirId(Long id, String mensagem) {
        if (id == null) {
            throw new ValidacaoException(mensagem);
        }
    }
}