package controller;

import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.util.StringConverter;
import model.LoteEstoque;
import model.Produto;
import service.EstoqueService;
import service.ProdutoService;

import java.net.URL;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;

public class EstoqueController implements Initializable {

    @FXML private TextField txtBuscaLote;
    @FXML private ComboBox<String> cbFiltroLotes;
    @FXML private Button btnNovoLote;

    @FXML private TableView<LoteEstoque> tabelaEstoque;
    @FXML private TableColumn<LoteEstoque, String> colProduto;
    @FXML private TableColumn<LoteEstoque, String> colLote;
    @FXML private TableColumn<LoteEstoque, String> colValidade;
    @FXML private TableColumn<LoteEstoque, Number> colQtd;
    @FXML private TableColumn<LoteEstoque, String> colSituacao;

    @FXML private Label lblLegendaAVencer;
    @FXML private Label lblTotalEncontrados;

    @FXML private ComboBox<Produto> cbProduto;
    @FXML private TextField txtNumeroLote;
    @FXML private DatePicker dpValidade;
    @FXML private Spinner<Integer> spQuantidade;
    @FXML private CheckBox chkLoteAtivo;
    @FXML private HBox boxAlertaValidade;
    @FXML private Label lblAlertaValidade;
    @FXML private Button btnSalvarLote;
    @FXML private Button btnExcluirLote;
    @FXML private Button btnCancelarLote;

    private EstoqueService estoqueService;
    private ProdutoService produtoService;
    private final ObservableList<LoteEstoque> listaLotes = FXCollections.observableArrayList();
    private FilteredList<LoteEstoque> listaFiltrada;
    private final DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private LoteEstoque loteSelecionado;

    private EstoqueService getEstoqueService() {
        if (estoqueService == null) estoqueService = new EstoqueService();
        return estoqueService;
    }

    private ProdutoService getProdutoService() {
        if (produtoService == null) produtoService = new ProdutoService();
        return produtoService;
    }

    @Override
    public void initialize(URL url, ResourceBundle resourceBundle) {
        spQuantidade.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(0, 10000, 0));
        cbFiltroLotes.setItems(FXCollections.observableArrayList("Todos os lotes", "Disponíveis", "A vencer", "Vencidos", "Sem estoque"));
        cbFiltroLotes.getSelectionModel().selectFirst();

        configurarComboBoxProdutos();
        configurarColunas();
        carregarLotes();
        configurarFiltros();
        configurarSelecaoTabela();
    }

    private void configurarComboBoxProdutos() {
        try {
            List<Produto> produtos = getProdutoService().listarTodos();
            cbProduto.setItems(FXCollections.observableArrayList(produtos));
            cbProduto.setConverter(new StringConverter<>() {
                @Override
                public String toString(Produto p) {
                    return p != null ? p.getNome() : "";
                }
                @Override
                public Produto fromString(String string) { return null; }
            });
        } catch (Throwable ignored) {}
    }

    private void configurarColunas() {
        colProduto.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getProduto() != null ? cell.getValue().getProduto().getNome() : ""));
        colLote.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getNumeroLote()));
        colValidade.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getDataValidade() != null ? cell.getValue().getDataValidade().format(formatter) : ""));
        colQtd.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getQuantidade()));
        colSituacao.setCellValueFactory(cell -> {
            LoteEstoque l = cell.getValue();
            boolean vencido = l.getDataValidade() != null && l.getDataValidade().isBefore(LocalDate.now());
            boolean aVencer = l.getDataValidade() != null && !vencido && l.getDataValidade().isBefore(LocalDate.now().plusDays(30));
            if (vencido) return new SimpleStringProperty("Vencido");
            if (aVencer) return new SimpleStringProperty("A vencer");
            if (l.getQuantidade() <= 0) return new SimpleStringProperty("Sem estoque");
            return new SimpleStringProperty("Disponível");
        });
    }

    private void carregarLotes() {
        try {
            listaLotes.clear();
            List<Produto> produtos = getProdutoService().listarTodos();
            List<LoteEstoque> todos = new ArrayList<>();
            for (Produto p : produtos) {
                todos.addAll(getEstoqueService().listarLotesDisponiveis(p.getId()));
            }
            todos.addAll(getEstoqueService().listarLotesVencidos());
            listaLotes.addAll(todos);
            listaFiltrada = new FilteredList<>(listaLotes, l -> true);
            tabelaEstoque.setItems(listaFiltrada);
            atualizarContador();
        } catch (Throwable ignored) {
            listaFiltrada = new FilteredList<>(listaLotes, l -> true);
            tabelaEstoque.setItems(listaFiltrada);
            atualizarContador();
        }
    }

    private void configurarFiltros() {
        txtBuscaLote.textProperty().addListener((obs, o, n) -> filtrar());
        cbFiltroLotes.valueProperty().addListener((obs, o, n) -> filtrar());
    }

    private void filtrar() {
        String busca = txtBuscaLote.getText() != null ? txtBuscaLote.getText().toLowerCase().trim() : "";
        String filtro = cbFiltroLotes.getValue();

        listaFiltrada.setPredicate(lote -> {
            boolean bateNomeOuLote = busca.isEmpty() ||
                    (lote.getNumeroLote() != null && lote.getNumeroLote().toLowerCase().contains(busca)) ||
                    (lote.getProduto() != null && lote.getProduto().getNome().toLowerCase().contains(busca));

            boolean vencido = lote.getDataValidade() != null && lote.getDataValidade().isBefore(LocalDate.now());
            boolean aVencer = lote.getDataValidade() != null && !vencido && lote.getDataValidade().isBefore(LocalDate.now().plusDays(30));

            boolean bateFiltro = true;
            if ("Disponíveis".equals(filtro)) {
                bateFiltro = lote.getQuantidade() > 0 && !vencido;
            } else if ("A vencer".equals(filtro)) {
                bateFiltro = aVencer;
            } else if ("Vencidos".equals(filtro)) {
                bateFiltro = vencido;
            } else if ("Sem estoque".equals(filtro)) {
                bateFiltro = lote.getQuantidade() <= 0;
            }

            return bateNomeOuLote && bateFiltro;
        });
        atualizarContador();
    }

    private void atualizarContador() {
        int total = listaFiltrada != null ? listaFiltrada.size() : 0;
        lblTotalEncontrados.setText(total + " lotes encontrados");
    }

    private void configurarSelecaoTabela() {
        tabelaEstoque.getSelectionModel().selectedItemProperty().addListener((obs, antigo, novo) -> {
            if (novo != null) {
                loteSelecionado = novo;
                preencherFormulario(novo);
            }
        });
    }

    private void preencherFormulario(LoteEstoque lote) {
        if (lote.getProduto() != null) {
            for (Produto p : cbProduto.getItems()) {
                if (p.getId().equals(lote.getProduto().getId())) {
                    cbProduto.getSelectionModel().select(p);
                    break;
                }
            }
        }
        txtNumeroLote.setText(lote.getNumeroLote());
        dpValidade.setValue(lote.getDataValidade());
        spQuantidade.getValueFactory().setValue(lote.getQuantidade());
        chkLoteAtivo.setSelected(lote.isAtivo());
        if (btnExcluirLote != null) {
            btnExcluirLote.setVisible(true);
        }

        if (lote.getDataValidade() != null) {
            long dias = ChronoUnit.DAYS.between(LocalDate.now(), lote.getDataValidade());
            if (dias < 0) {
                boxAlertaValidade.setVisible(true);
                lblAlertaValidade.setText("Lote vencido há " + Math.abs(dias) + " dias.");
            } else if (dias <= 30) {
                boxAlertaValidade.setVisible(true);
                lblAlertaValidade.setText("Vencimento em " + dias + " dias.");
            } else {
                boxAlertaValidade.setVisible(false);
            }
        } else {
            boxAlertaValidade.setVisible(false);
        }
    }

    @FXML
    public void limparFormularioParaNovoLote() {
        loteSelecionado = null;
        tabelaEstoque.getSelectionModel().clearSelection();
        cbProduto.getSelectionModel().clearSelection();
        txtNumeroLote.clear();
        dpValidade.setValue(null);
        spQuantidade.getValueFactory().setValue(0);
        chkLoteAtivo.setSelected(true);
        boxAlertaValidade.setVisible(false);
        if (btnExcluirLote != null) {
            btnExcluirLote.setVisible(false);
        }
    }

    @FXML
    public void excluirLote() {
        if (loteSelecionado == null) return;
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, "Deseja desativar o lote " + loteSelecionado.getNumeroLote() + "?", ButtonType.YES, ButtonType.NO);
        alert.setHeaderText("Exclusão lógica de lote");
        alert.showAndWait();

        if (alert.getResult() == ButtonType.YES) {
            try {
                loteSelecionado.setAtivo(false);
                carregarLotes();
                limparFormularioParaNovoLote();
            } catch (Exception ex) {
                new Alert(Alert.AlertType.ERROR, ex.getMessage()).showAndWait();
            }
        }
    }

    @FXML
    public void salvarLote() {
        try {
            Produto p = cbProduto.getValue();
            String num = txtNumeroLote.getText();
            LocalDate val = dpValidade.getValue();
            int qtd = spQuantidade.getValue();

            if (loteSelecionado == null) {
                LoteEstoque novo = new LoteEstoque(p, num, val, qtd);
                novo.setAtivo(chkLoteAtivo.isSelected());
                getEstoqueService().darEntradaLote(novo);
            } else {
                loteSelecionado.setProduto(p);
                loteSelecionado.setNumeroLote(num);
                loteSelecionado.setDataValidade(val);
                loteSelecionado.setQuantidade(qtd);
                loteSelecionado.setAtivo(chkLoteAtivo.isSelected());
            }
            carregarLotes();
            limparFormularioParaNovoLote();
        } catch (Exception ex) {
            Alert alert = new Alert(Alert.AlertType.ERROR, ex.getMessage());
            alert.showAndWait();
        }
    }

    @FXML
    public void cancelarEdicao() {
        limparFormularioParaNovoLote();
    }
}
