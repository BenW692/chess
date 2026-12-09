package client;

import chess.*;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import static java.lang.Integer.parseInt;
import static ui.EscapeSequences.*;
import static ui.EscapeSequences.RESET_BG_COLOR;
import static ui.EscapeSequences.RESET_TEXT_COLOR;

public class BoardDrawer {
    // Board dimensions.
    private  final int boardSizeInSquares = 8;
    private  final int squareSizeInPaddedChars = 3;
    private  final int lineWidthInPaddedChars = 0;

    // Padded characters.
    private  final String threespaces = "   ";

    private ChessBoard gameBoard;
    private PrintStream outStream;
    private  ChessGame.TeamColor userTeamColor;


    public BoardDrawer (PrintStream outStream, ChessGame.TeamColor userTeamColor) {
        this.outStream = outStream;
        this.userTeamColor = userTeamColor;
    }

    public void displayMoveOptions(String pos, ChessGame chessGame) {
        ChessPosition startPos = getPositionFromString(pos);
        Collection <ChessMove> validMoves = chessGame.validMoves(startPos);
        Collection<ChessPosition> validEndPositions = new ArrayList<>();
        if (chessGame.getBoard().getPiece(startPos) == null) {
            outStream.print(SET_TEXT_COLOR_RED);
            outStream.print("Error: there is no piece at that position, so no valid moves can be highlighted.\n");
            return;
        }
        for (var move : validMoves)
        {
            validEndPositions.add(move.getEndPosition());
        }
        displayChessBoard(outStream, chessGame.getBoard(), validEndPositions);
    }

    public static ChessPosition getPositionFromString(String pos) {
        ChessPosition chessPosition;
        List<String> cols = List.of("a", "b", "c", "d", "e", "f", "g", "h");
        if (pos.length() != 2) {chessPosition = null;}
        else {
            int row = (int) parseInt(pos.substring(1, 2));
            // we have to add one to the column because it is on list notation
            int col = cols.indexOf(pos.substring(0, 1)) + 1;
            chessPosition = new ChessPosition(row, col);
        }
        return chessPosition;
    }

    public void displayChessBoard(PrintStream out, ChessBoard board, Collection<ChessPosition> positions) {
        gameBoard = board;
        out.print(ERASE_SCREEN);
        drawColDescr(out);
        drawChessBoard(out, positions);
        drawColDescr(out);
        out.print(SET_BG_COLOR_BLACK);
        out.print(SET_TEXT_COLOR_WHITE);
        outStream.print(RESET_TEXT_COLOR);
        outStream.print(RESET_BG_COLOR);
    }

    private  void drawColDescr(PrintStream out) {
        setDarkGreen(out);
        out.print(threespaces);
        String[] headers = {" a ", " b ", " c ", " d ", " e ", " f ", " g ", " h "};
        for (int boardCol = 0; boardCol < boardSizeInSquares; ++boardCol) {
            if (userTeamColor == ChessGame.TeamColor.WHITE){
                drawHeader(out, headers[boardCol]);
            }
            else {drawHeader(out, headers[boardSizeInSquares - 1 - boardCol]);}
            if (boardCol < boardSizeInSquares - 1) {
                out.print(threespaces.repeat(lineWidthInPaddedChars));
            }
        }
        out.print(threespaces);
        setBlack(out);
        out.println();
    }

    private  void drawHeader(PrintStream out, String headerText) {
        int prefixLength = squareSizeInPaddedChars / 2;
        int suffixLength = squareSizeInPaddedChars / 2;

        out.print(threespaces.repeat(prefixLength));
        out.print(headerText);
        out.print(threespaces.repeat(suffixLength));
    }

    private  void drawChessBoard(PrintStream out, Collection<ChessPosition> positions) {

        for (int boardRow = 0; boardRow < boardSizeInSquares; ++boardRow) {
            drawRowOfSquares(out, boardRow, positions);
        }
    }

    private  void drawRowOfSquares(PrintStream out, int boardRow, Collection<ChessPosition> positions) {
        List<String> rowInd = List.of(" 8 ", " 7 ", " 6 ", " 5 ", " 4 ", " 3 ", " 2 ", " 1 ");
        for (int squareRow = 0; squareRow < squareSizeInPaddedChars; ++squareRow) {
            for (int boardCol = 0; boardCol < boardSizeInSquares + 2; ++boardCol) {
                if (boardCol == 0 || boardCol == boardSizeInSquares + 1) {
                    printBoardBorderColumn(out, boardRow, squareRow, rowInd);
                } else {
                    printBoardSquares(out, boardRow, boardCol, squareRow, positions);
                }
                setBlack(out);
            }
            out.print("\n");
        }
    }

    private  void printBoardSquares(PrintStream out, int boardRow, int boardCol, int squareRow, Collection<ChessPosition> positions) {
        int boardRowType = boardRow % 2;
        ChessPosition pos = null;
        if (userTeamColor == ChessGame.TeamColor.WHITE) {
            pos = new ChessPosition(8 - boardRow, boardCol);
        }
        else {
            pos = new ChessPosition(boardRow + 1, 9 - boardCol);
        }
        if (boardRowType != 0) {
            if (boardCol % 2 == 0) {
                if (positions.contains(pos)) {
                    setBlue(out);
                }
                else {
                    setLightGray(out);
                }
            } else {
                if (positions.contains(pos)) {
                    setBlue(out);
                }
                else {
                    setDarkGray(out);
                }
            }
        }
        else {
            if (boardCol % 2 == 0) {
                if (positions.contains(pos)) {
                    setBlue(out);
                }
                else {
                    setDarkGray(out);
                }
            } else {
                if (positions.contains(pos)) {
                    setBlue(out);
                }
                else {
                    setLightGray(out);
                }
            }
        }

        if (squareRow == squareSizeInPaddedChars / 2) {
            int prefixLength = squareSizeInPaddedChars / 2;
            int suffixLength = squareSizeInPaddedChars / 2;
            out.print(threespaces.repeat(prefixLength));
            // we have to subtract 1 off the column for the first col that is the number label
            placePiece(out, boardRow, boardCol -1);
            out.print(threespaces.repeat(suffixLength));
        } else {
            out.print(threespaces.repeat(squareSizeInPaddedChars));

        }
    }

    private  void printBoardBorderColumn(PrintStream out, int boardRow, int squareRow, List<String> rowInd) {
        setDarkGreen(out);
        if (squareRow == squareSizeInPaddedChars / 2) {
            if (userTeamColor == ChessGame.TeamColor.WHITE) {
                out.print(rowInd.get(boardRow));
            }
            else {
                out.print(rowInd.get(boardSizeInSquares - 1 - boardRow));}
        }
        else {
            out.print(threespaces);}
    }

    private void placePiece(PrintStream out, int boardRow, int boardCol) {
        ChessPiece chessPiece = null;
        if (userTeamColor == ChessGame.TeamColor.BLACK) {
            chessPiece = gameBoard.getPiece(new ChessPosition(boardRow+1, 8 - boardCol));
        }
        else {
            chessPiece = gameBoard.getPiece(new ChessPosition(8 - boardRow, boardCol+1));
        }
        if (chessPiece == null){
            out.print("   ");
        }
        else {
            if (chessPiece.getTeamColor() == ChessGame.TeamColor.WHITE) {
                out.print(SET_TEXT_COLOR_WHITE);
            }
            else {out.print(SET_TEXT_COLOR_BLACK);}
            out.print(" " + chessPiece.toString().toUpperCase().charAt(1) + " ");
        }
    }

    private  void setLightGray(PrintStream out) {
        out.print(SET_BG_COLOR_LIGHT_GREY);
        out.print(SET_TEXT_COLOR_BLACK);
    }

    private  void setDarkGray(PrintStream out) {
        out.print(SET_BG_COLOR_DARK_GREY);
        out.print(SET_TEXT_COLOR_WHITE);
    }

    private void setDarkGreen(PrintStream out) {
        out.print(SET_BG_COLOR_DARK_GREEN);
        out.print(SET_TEXT_COLOR_BLACK);
    }

    private void setBlue(PrintStream out) {
        out.print(SET_BG_COLOR_BLUE);
        out.print(SET_TEXT_COLOR_BLUE);
    }

    private  void setBlack(PrintStream out) {
        out.print(SET_BG_COLOR_BLACK);
        out.print(SET_TEXT_COLOR_BLACK);
    }

}
