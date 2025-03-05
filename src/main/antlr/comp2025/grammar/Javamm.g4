grammar Javamm;

@header {
    package pt.up.fe.comp2025;
}

CLASS : 'class' ;
INT : 'int' ;
PUBLIC : 'public' ;
RETURN : 'return' ;

INTEGER : [0-9] ;
ID : [a-zA-Z]+ ;

//Comments
COMMENT : '/*' .*? '*/' -> skip ;
LINE_COMMENT : '//' .*? '\n' -> skip ;

WS : [ \t\n\r\f]+ -> skip ;

program
    : (importDecl) * classDecl EOF
    ;

importDecl
    : 'import' path+=ID ('.' path+=ID)* ';'
    ;

classDecl
    : 'class' className+=ID ('extends' superClass+=ID)? '{' varDecl* methodDecl* '}'
    ;

varDecl locals[boolean isArray=false]
    : type name=ID ';' ('[' ']'{$isArray=true;})?
    ;

type
    :'int' '[' ']' #IntArray
    | 'int' '...'  #InVar
    | 'boolean'   #Boolean
    | 'int'       #Int
    | ID         #Indentifier
    ;



methodDecl locals[boolean isPublic=false]
    : (PUBLIC {$isPublic=true;})?
        returnType=type methodName=ID '(' (param (',' param)*)? ')' '{' varDecl* stmt* '}'
    | (PUBLIC {$isPublic=true;})?
        'static' 'void' 'main' '(' 'String' '[' ']' args=ID ')' '{' varDecl* stmt* '}'
    ;

param
    : type name=ID
    ;

stmt
    : expr '=' expr ';' #AssignStmt //
    | RETURN expr ';' #ReturnStmt
    ;

expr
    : expr op= '*' expr #BinaryExpr //
    | expr op= '+' expr #BinaryExpr //
    | value=INTEGER #IntegerLiteral //
    | name=ID #VarRefExpr //
    ;

