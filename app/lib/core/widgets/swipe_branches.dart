import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

/// Le schede del menu in basso, una accanto all'altra: si passa dall'una
/// all'altra trascinando il dito a destra o a sinistra (swipe), oppure
/// toccando il menu (allora la pagina scorre da sola).
///
/// [branches]: i rami del router visibili a questo utente, nell'ordine del
/// menu (es. il commesso non ha la scheda "Negozio").
///
/// Ogni scheda tiene il suo stato (posizione nella lista, schermate aperte)
/// anche quando non si vede, come con il menu normale.
class SwipeBranches extends StatefulWidget {
  const SwipeBranches({
    super.key,
    required this.navigationShell,
    required this.children,
    required this.branches,
  });

  final StatefulNavigationShell navigationShell;
  final List<Widget> children;
  final List<int> branches;

  @override
  State<SwipeBranches> createState() => _SwipeBranchesState();
}

class _SwipeBranchesState extends State<SwipeBranches> {
  late final PageController _controller = PageController(initialPage: _pageOfCurrentBranch);

  /// true mentre la pagina scorre perché si è toccato il menu: le pagine
  /// attraversate (es. da Vetrina a Profilo si passa per Promozioni) non
  /// devono cambiare la scheda.
  bool _scrollingFromMenu = false;

  int get _pageOfCurrentBranch {
    final page = widget.branches.indexOf(widget.navigationShell.currentIndex);
    return page < 0 ? 0 : page;
  }

  @override
  void didUpdateWidget(SwipeBranches oldWidget) {
    super.didUpdateWidget(oldWidget);
    // Scheda cambiata dal menu in basso: la pagina scorre fin lì.
    final target = _pageOfCurrentBranch;
    if (_controller.hasClients && _controller.page?.round() != target) {
      _scrollTo(target);
    }
  }

  Future<void> _scrollTo(int page) async {
    _scrollingFromMenu = true;
    try {
      await _controller.animateToPage(page, duration: const Duration(milliseconds: 280), curve: Curves.easeOutCubic);
    } finally {
      _scrollingFromMenu = false;
    }
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return PageView(
      controller: _controller,
      // Swipe finito: si dice al router quale scheda è aperta (così si
      // aggiornano il menu in basso e l'indirizzo della schermata).
      onPageChanged: (page) {
        if (_scrollingFromMenu) return;
        final branch = widget.branches[page];
        if (branch != widget.navigationShell.currentIndex) {
          widget.navigationShell.goBranch(branch);
        }
      },
      children: [
        for (final branch in widget.branches) _KeepAlive(child: widget.children[branch]),
      ],
    );
  }
}

/// Non distrugge la scheda quando esce dallo schermo.
class _KeepAlive extends StatefulWidget {
  const _KeepAlive({required this.child});

  final Widget child;

  @override
  State<_KeepAlive> createState() => _KeepAliveState();
}

class _KeepAliveState extends State<_KeepAlive> with AutomaticKeepAliveClientMixin {
  @override
  bool get wantKeepAlive => true;

  @override
  Widget build(BuildContext context) {
    super.build(context);
    return widget.child;
  }
}
