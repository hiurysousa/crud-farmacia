package controller;

import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import model.LoteEstoque;
import model.Produto;
import model.Venda;
import model.enums.StatusVenda;
import service.EstoqueService;
import service.ProdutoService;
import service.VendaService;

import java.net.URL;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;

public class DashboardController implements Initializable {

    @FXML private Label lblSaudacao;
    @FXML private Label lblTotalVendasHoje;
    @FXML private Label lblLotesAVencer;
    @FXML private Label lblProdutosSemEstoque;

    @FXML private Button btnAcaoNovaVenda;
    @FXML private Button btnAcaoConsultarEstoque;
    @FXML private Button btnAcaoCadastrarCliente;
    @FXML private Button btnVerEstoque;

    @FXML private TableView<LoteEstoque> tabelaAlertas;
    @FXML private TableColumn<LoteEstoque, String> colProduto;
    @FXML private TableColumn<LoteEstoque, String> colLote;
    @FXML private TableColumn<LoteEstoque, String> colValidade;
    @FXML private TableColumn<LoteEstoque, Number> colQuantidade;
    @FXML private TableColumn<LoteEstoque, String> colSituacao;

    private EstoqueService estoqueService;
    private ProdutoService produtoService;
    private VendaService vendaService;
    private final DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @Override
    public void initialize(URL url, ResourceBundle resourceBundle) {
        configurarColunas();
        carregarDados();
    }

    private EstoqueService getEstoqueService() {
        if (estoqueService == null) {
            estoqueService = new EstoqueService();
        }
        return estoqueService;
    }

    private ProdutoService getProdutoService() {
        if (produtoService == null) {
            produtoService = new ProdutoService();
        }
        return produtoService;
    }

    private VendaService getVendaService() {
        if (vendaService == null) {
            vendaService = new VendaService();
        }
        return vendaService;
    }

    private void configurarColunas() {
        colProduto.setCellValueFactory(cellData -> {
            LoteEstoque lote = cellData.getValue();
            String nome = lote.getProduto() != null ? lote.getProduto().getNome() : "Não informado";
            return new SimpleStringProperty(nome);
        });

        colLote.setCellValueFactory(cellData -> new SimpleStringProperty(cellData.getValue().getNumeroLote()));

        colValidade.setCellValueFactory(cellData -> {
            if (cellData.getValue().getDataValidade() != null) {
                return new SimpleStringProperty(cellData.getValue().getDataValidade().format(formatter));
            }
            return new SimpleStringProperty("-");
        });

        colQuantidade.setCellValueFactory(cellData -> new SimpleIntegerProperty(cellData.getValue().getQuantidade()));

        colSituacao.setCellValueFactory(cellData -> {
            LoteEstoque lote = cellData.getValue();
            LocalDate val = lote.getDataValidade();
            boolean vencido = val != null && val.isBefore(LocalDate.now());
            boolean aVencer = val != null && !vencido && val.isBefore(LocalDate.now().plusDays(30));

            if (vencido) {
                return new SimpleStringProperty("Vencido");
            } else if (aVencer) {
                return new SimpleStringProperty("Próximo do vencimento");
            } else if (lote.getQuantidade() <= 0) {
                return new SimpleStringProperty("Sem estoque");
            }
            return new SimpleStringProperty("Disponível");
        });
    }

    private void carregarDados() {
        try {
            List<Produto> produtos = getProdutoService().listarTodos();
            List<LoteEstoque> todos = new ArrayList<>();
            long countProdutosSemEstoque = 0;

            for (Produto p : produtos) {
                List<LoteEstoque> lotesDoProduto = getEstoqueService().listarPorProduto(p.getId());
                todos.addAll(lotesDoProduto);

                int saldoDisponivel = lotesDoProduto.stream()
                        .filter(l -> l.isAtivo()
                                && l.getQuantidade() > 0
                                && l.getDataValidade() != null
                                && !l.getDataValidade().isBefore(LocalDate.now()))
                        .mapToInt(LoteEstoque::getQuantidade)
                        .sum();
                if (saldoDisponivel <= 0) {
                    countProdutosSemEstoque++;
                }
            }

            ObservableList<LoteEstoque> obsAlertas = FXCollections.observableArrayList();
            long countAVencer = 0;

            for (LoteEstoque l : todos) {
                if (!l.isAtivo()) continue;
                LocalDate val = l.getDataValidade();
                boolean vencido = val != null && val.isBefore(LocalDate.now());
                boolean aVencer = val != null && !vencido && val.isBefore(LocalDate.now().plusDays(30));

                if (vencido || aVencer || l.getQuantidade() <= 0) {
                    obsAlertas.add(l);
                }
                if (aVencer) countAVencer++;
            }

            LocalDate hoje = LocalDate.now();
            List<Venda> vendasHoje = getVendaService().listarPorPeriodo(
                    hoje.atStartOfDay(),
                    hoje.atTime(LocalTime.MAX)
            );
            long totalVendasHoje = vendasHoje.stream()
                    .filter(v -> v.getStatus() == StatusVenda.CONCLUIDA)
                    .count();

            tabelaAlertas.setItems(obsAlertas);
            lblLotesAVencer.setText(String.valueOf(countAVencer));
            lblProdutosSemEstoque.setText(String.valueOf(countProdutosSemEstoque));
            lblTotalVendasHoje.setText(String.valueOf(totalVendasHoje));
        } catch (Throwable e) {
            e.printStackTrace();
            // Se o banco não estiver configurado no momento, mantém a interface aberta sem travar
            lblTotalVendasHoje.setText("0");
            lblLotesAVencer.setText("0");
            lblProdutosSemEstoque.setText("0");
        }
    }

    @FXML
    private void abrirNovaVenda() {
        if (PrincipalController.getInstancia() != null) {
            PrincipalController.getInstancia().navegarParaVendas();
        }
    }

    @FXML
    private void abrirConsultarEstoque() {
        if (PrincipalController.getInstancia() != null) {
            PrincipalController.getInstancia().navegarParaEstoque();
        }
    }

    @FXML
    private void abrirCadastrarCliente() {
        if (PrincipalController.getInstancia() != null) {
            PrincipalController.getInstancia().navegarParaPessoas();
        }
    }
}
